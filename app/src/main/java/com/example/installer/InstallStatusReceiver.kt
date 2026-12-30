package com.example.installer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import com.example.notifications.UpdateNotifier

class InstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val packageName = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME) ?: "App"
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
        val label = intent.getStringExtra(EXTRA_APP_LABEL) ?: packageName

        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        if (status == PackageInstaller.STATUS_SUCCESS) {
            InstallResults.finish(sessionId, Result.success(Unit))
        } else if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val reason = if (status == PackageInstaller.STATUS_FAILURE_ABORTED) "Install cancelled." else message
            InstallResults.finish(sessionId, Result.failure(IllegalStateException(reason.ifBlank { "Install failed ($status)." })))
        }

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        context.startActivity(confirmIntent)
                    } catch (e: Exception) {
                        Log.w("InstallStatus", "Could not launch confirmation intent", e)
                        UpdateNotifier.notifyInstallResult(
                            context,
                            "Action needed: $label",
                            "Open Goat Store to confirm installation.",
                            packageName.hashCode()
                        )
                    }
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                Log.i("InstallStatus", "Installed $packageName successfully")
                UpdateNotifier.notifyInstallResult(
                    context,
                    "$label installed",
                    "Package $packageName updated successfully.",
                    packageName.hashCode()
                )
            }

            else -> {
                Log.e("InstallStatus", "Install failed ($status) for $packageName: $message")
                UpdateNotifier.notifyInstallResult(
                    context,
                    "Install failed: $label",
                    message.ifBlank { "Installer returned status code $status." },
                    packageName.hashCode()
                )
            }
        }
    }

    companion object {
        const val EXTRA_APP_LABEL = "extra_app_label"
    }
}
