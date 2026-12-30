package com.example.installer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.model.ApkInspectionResult
import com.example.model.InstalledPackageState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.withContext
import com.example.data.StoreFiles
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class ApkInstallerManager(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun getInstalledState(packageName: String): InstalledPackageState? {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(packageName)
            }
            InstalledPackageState(
                packageName = packageName,
                versionName = info.versionName ?: "unknown",
                versionCode = vCode,
                installerPackage = installer
            )
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun openApp(packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    fun openUnknownSourcesSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun canRequestInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    suspend fun downloadAndInstallApk(
        apkUrl: String,
        expectedSha256: String,
        appLabel: String,
        packageName: String,
        onProgress: (percent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit,
        onVerifying: () -> Unit,
        onInstalling: () -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "goat_${packageName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.apk")
        try {
            require(apkUrl.startsWith("https://", ignoreCase = true)) {
                "Only verified HTTPS APK URLs are allowed."
            }
            val request = Request.Builder().url(apkUrl).apply {
                // Lets the admin download apps that are still waiting for review.
                if (StoreFiles.isStoreFile(apkUrl)) StoreFiles.token()?.let { header("Authorization", "Bearer $it") }
            }.build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Download failed: HTTP ${response.code}"))
                }
                val body = response.body ?: return@withContext Result.failure(IllegalStateException("Empty APK response."))
                val total = body.contentLength().coerceAtLeast(0L)
                var downloaded = 0L
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var lastPct = -1
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct, downloaded, total)
                            }
                        }
                    }
                }
            }

            onVerifying()
            if (expectedSha256.isNotBlank()) {
                val actualHash = computeSha256(tempFile)
                if (!actualHash.equals(expectedSha256.trim(), ignoreCase = true)) {
                    tempFile.delete()
                    return@withContext Result.failure(
                        SecurityException("SHA-256 checksum mismatch! Update blocked for safety.")
                    )
                }
            }

            onInstalling()
            val installRes = commitPackageSession(tempFile, appLabel, packageName)
            installRes
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tempFile.delete()
        }
    }

    suspend fun inspectLocalApk(uri: Uri): Result<ApkInspectionResult> = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "inspect_${System.currentTimeMillis()}.apk")
        try {
            val resolver = context.contentResolver
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(IllegalStateException("Cannot open selected APK."))

            val pm = context.packageManager
            val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(tempFile.absolutePath, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(tempFile.absolutePath, 0)
            } ?: return@withContext Result.failure(IllegalArgumentException("Selected file is not a valid Android APK."))

            archiveInfo.applicationInfo?.let { appInfo ->
                appInfo.sourceDir = tempFile.absolutePath
                appInfo.publicSourceDir = tempFile.absolutePath
            }
            val label = archiveInfo.applicationInfo?.loadLabel(pm)?.toString()
                ?: archiveInfo.packageName
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                archiveInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                archiveInfo.versionCode.toLong()
            }
            val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                archiveInfo.applicationInfo?.minSdkVersion?.toLong() ?: 24L
            } else {
                24L
            }
            val sha256 = computeSha256(tempFile)
            val sizeBytes = tempFile.length()

            Result.success(
                ApkInspectionResult(
                    packageName = archiveInfo.packageName,
                    appName = label,
                    versionName = archiveInfo.versionName ?: "1.0.0",
                    versionCode = vCode,
                    minSdk = minSdk,
                    sizeBytes = sizeBytes,
                    sha256 = sha256
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tempFile.delete()
        }
    }

    suspend fun installLocalApk(uri: Uri, expectedSha256: String = "", appLabel: String = "App"): Result<Unit> =
        withContext(Dispatchers.IO) {
            val tempFile = File(context.cacheDir, "local_install_${System.currentTimeMillis()}.apk")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected APK."))

                if (expectedSha256.isNotBlank()) {
                    val actual = computeSha256(tempFile)
                    if (!actual.equals(expectedSha256.trim(), ignoreCase = true)) {
                        return@withContext Result.failure(
                            SecurityException("SHA-256 verification failed. Package rejected.")
                        )
                    }
                }
                val pm = context.packageManager
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(tempFile.absolutePath, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(tempFile.absolutePath, 0)
                }
                val pkg = info?.packageName ?: context.packageName
                commitPackageSession(tempFile, appLabel, pkg)
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                tempFile.delete()
            }
        }

    private suspend fun commitPackageSession(apkFile: File, appLabel: String, packageName: String): Result<Unit> {
        return try {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(packageName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }
            val sessionId = installer.createSession(params)
            val answer = InstallResults.expect(sessionId)
            installer.openSession(sessionId).use { session ->
                FileInputStream(apkFile).use { input ->
                    session.openWrite("goat_package", 0, apkFile.length()).use { output ->
                        input.copyTo(output)
                        session.fsync(output)
                    }
                }
                val callbackIntent = Intent(context, InstallStatusReceiver::class.java).apply {
                    putExtra(InstallStatusReceiver.EXTRA_APP_LABEL, appLabel)
                }
                val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val statusPendingIntent = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    callbackIntent,
                    pendingIntentFlags
                )
                session.commit(statusPendingIntent.intentSender)
            }
            withTimeoutOrNull(10 * 60_000L) { answer.await() }
                ?: Result.failure(IllegalStateException("Installation was not confirmed."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = fis.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
