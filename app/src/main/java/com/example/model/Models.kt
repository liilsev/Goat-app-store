package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MainTab(val route: String) {
    STORE("store"),
    DOWNLOADS("downloads"),
    PUBLISH("publish"),
    DASHBOARD("dashboard"),
    ANALYTICS("analytics"),
    ADMIN("admin")
}

enum class AdminSubTab(val label: String) {
    REVIEWS("Reviews"),
    PUBLISH("Publish"),
    USERS("Users"),
    ANALYTICS("Analytics"),
    LOGS("Logs"),
    VAULT("Vault")
}

enum class ReleaseChannel(val label: String) {
    STABLE("Stable"),
    BETA("Beta"),
    INTERNAL("Internal");

    companion object {
        fun fromRaw(raw: String): ReleaseChannel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STABLE
    }
}

enum class AppCategory(val label: String) {
    UTILITIES("Utilities"),
    PRODUCTIVITY("Productivity"),
    MEDIA("Media"),
    DEVTOOLS("DevTools"),
    SYSTEM("System"),
    SECURITY("Security");

    companion object {
        fun fromRaw(raw: String): AppCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UTILITIES
    }
}

enum class DownloadStatus(val label: String) {
    QUEUED("Queued"),
    DOWNLOADING("Downloading"),
    VERIFYING("Verifying"),
    INSTALLING("Installing"),
    INSTALLED("Installed"),
    FAILED("Failed"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String): DownloadStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: QUEUED
    }
}

enum class CrashSeverity(val label: String) {
    FATAL("Fatal"),
    ERROR("Error"),
    WARNING("Warning");

    companion object {
        fun fromRaw(raw: String): CrashSeverity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ERROR
    }
}

enum class CrashStatus(val label: String) {
    OPEN("Open"),
    INVESTIGATING("Investigating"),
    RESOLVED("Resolved");

    companion object {
        fun fromRaw(raw: String): CrashStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class ManagedApp(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val publisherName: String = "",
    val isOfficialPublisher: Boolean = false,
    val visibility: String = "STORE",
    val name: String = "",
    val packageName: String = "",
    val category: String = "UTILITIES",
    val channel: String = "STABLE",
    val description: String = "",
    val latestVersionName: String = "1.0.0",
    val latestVersionCode: Long = 1L,
    val minSdk: Long = 24L,
    val sizeBytes: Long = 0L,
    val downloadCount: Long = 0L,
    val activeUsersCount: Long = 0L,
    val crashCount: Long = 0L,
    val releaseNotes: String = "",
    val apkUrl: String = "",
    val iconUrl: String = "",
    val sha256: String = "",
    val accentHex: String = "#10B981",
    val iconSymbol: String = "apps",
    val forceUpdate: Boolean = false,
    val reviewNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        /** Publisher identity used for every app published through the admin dashboard. */
        const val OFFICIAL_PUBLISHER_NAME: String = "Goat Team\u00AE"
    }
}

@Keep
@IgnoreExtraProperties
data class AppRelease(
    @DocumentId val id: String = "",
    val appId: String = "",
    val visibility: String = "STORE",
    val versionName: String = "1.0.0",
    val versionCode: Long = 1L,
    val channel: String = "STABLE",
    val releaseNotes: String = "",
    val apkUrl: String = "",
    val sha256: String = "",
    val sizeBytes: Long = 0L,
    val publishedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val deviceModel: String = "",
    val accountStatus: String = "ACTIVE",
    val autoDownload: Boolean = true,
    val autoInstall: Boolean = false,
    val wifiOnly: Boolean = true,
    val notifyReleases: Boolean = true,
    val notifyInstalls: Boolean = true,
    val notifyCrashes: Boolean = false,
    val checkIntervalMinutes: Long = 60L,
    val installedCount: Long = 0L,
    @ServerTimestamp val lastActiveAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DownloadRecord(
    @DocumentId val id: String = "",
    val appId: String = "",
    val appName: String = "",
    val packageName: String = "",
    val versionName: String = "1.0.0",
    val versionCode: Long = 1L,
    val status: String = "QUEUED",
    val progressPercent: Long = 0L,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val errorMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CrashReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val appId: String = "",
    val appName: String = "",
    val packageName: String = "",
    val versionName: String = "",
    val versionCode: Long = 0L,
    val severity: String = "ERROR",
    val status: String = "OPEN",
    val title: String = "",
    val stackTrace: String = "",
    val deviceModel: String = "",
    val androidVersion: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AnalyticsEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val appId: String = "",
    val eventType: String = "SESSION_ACTIVE",
    val channel: String = "STABLE",
    val dayKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminGrant(
    @DocumentId val id: String = "",
    val email: String = "",
    val grantedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminVaultConfig(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val saltBase64: String = "",
    val hashBase64: String = "",
    val iterations: Long = 120000L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class InstalledPackageState(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val installerPackage: String?
)

data class ApkInspectionResult(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Long,
    val sizeBytes: Long,
    val sha256: String
)

data class PermissionHealth(
    val notificationsGranted: Boolean,
    val canRequestInstalls: Boolean,
    val deviceOwnerEnabled: Boolean,
    val supportsSilentUpdateApi: Boolean
)
