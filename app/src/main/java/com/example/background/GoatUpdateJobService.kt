package com.example.background

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.example.R
import com.example.installer.ApkInstallerManager
import com.example.model.ManagedApp
import com.example.notifications.UpdateNotifier
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class GoatUpdateJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid.isNullOrBlank()) {
            return false
        }
        serviceScope.launch {
            try {
                val db = FirebaseFirestore.getInstance(
                    applicationContext.getString(R.string.firestore_database_id)
                )
                val userDoc = db.collection("store_users").document(uid).get().await()
                val notifyReleases = userDoc.getBoolean("notifyReleases") ?: true
                val snapshot = db.collection("apps")
                    .whereEqualTo("visibility", "STORE")
                    .get()
                    .await()
                val apps = snapshot.toObjects(
                    ManagedApp::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                val installer = ApkInstallerManager(applicationContext)
                apps.forEach { app ->
                    val installed = installer.getInstalledState(app.packageName)
                    val seen = getSharedPreferences("goat_update_alerts", MODE_PRIVATE)
                    if (installed != null && app.latestVersionCode > installed.versionCode && notifyReleases &&
                        seen.getLong(app.id, 0L) < app.latestVersionCode
                    ) {
                        seen.edit().putLong(app.id, app.latestVersionCode).apply()
                        UpdateNotifier.notifyNewUpdate(
                            context = applicationContext,
                            appId = app.id,
                            appName = app.name,
                            versionName = app.latestVersionName,
                            releaseNotes = app.releaseNotes
                        )
                    }
                }
                Log.i("GoatUpdateJob", "Background check inspected ${apps.size} store apps")
            } catch (e: Exception) {
                Log.w("GoatUpdateJob", "Background update check failed: ${e.message}")
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        serviceScope.cancel()
        return true
    }

    companion object {
        private const val JOB_ID = 4401

        fun schedule(context: Context, intervalMinutes: Long, wifiOnly: Boolean) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            val clampedMinutes = intervalMinutes.coerceIn(15L, 1440L)
            val component = ComponentName(context, GoatUpdateJobService::class.java)
            val networkType = if (wifiOnly) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY
            val info = JobInfo.Builder(JOB_ID, component)
                .setPeriodic(clampedMinutes * 60_000L)
                .setRequiredNetworkType(networkType)
                .setPersisted(false)
                .build()
            scheduler.schedule(info)
        }

        fun cancel(context: Context) {
            context.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID)
        }
    }
}
