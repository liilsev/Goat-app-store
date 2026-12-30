package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import com.example.model.InstalledPackageState
import com.example.model.ManagedApp
import com.example.model.PermissionHealth
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.GlassCard
import com.example.ui.components.KpiTile
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytes
import com.example.ui.components.formatRelativeSeconds
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.MonoCodeStyle

@Composable
fun DashboardScreen(
    appsState: UiState<List<ManagedApp>>,
    downloadsState: UiState<List<DownloadRecord>>,
    installedMap: Map<String, InstalledPackageState>,
    profile: UserProfile?,
    permissionHealth: PermissionHealth,
    deviceOwnerCommand: String,
    onRefreshPermissions: () -> Unit,
    onOpenUnknownSources: () -> Unit,
    onUpdatePreference: (
        autoDownload: Boolean?,
        autoInstall: Boolean?,
        wifiOnly: Boolean?,
        notifyReleases: Boolean?,
        notifyInstalls: Boolean?,
        notifyCrashes: Boolean?,
        checkIntervalMinutes: Long?
    ) -> Unit,
    onSendTestNotification: () -> Unit,
    onCancelOrDeleteDownload: (DownloadRecord) -> Unit,
    myPublishedCount: Int = 0,
    myPendingCount: Int = 0,
    onOpenPublish: () -> Unit = {},
    onSignOut: () -> Unit,
    onMessage: (String) -> Unit,
    accountCard: @Composable () -> Unit = {},
    canPublish: Boolean = false
) {
    val context = LocalContext.current
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermissions()
        onMessage(if (granted) "Update notifications enabled." else "Notification permission denied.")
    }

    LaunchedEffect(Unit) {
        onRefreshPermissions()
    }

    val apps = (appsState as? UiState.Success)?.data ?: emptyList()
    val downloads = (downloadsState as? UiState.Success)?.data ?: emptyList()
    val pendingUpdates = apps.count { app ->
        val inst = installedMap[app.packageName]
        inst != null && app.latestVersionCode > inst.versionCode
    }
    val totalDownloads = apps.sumOf { it.downloadCount }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { accountCard() }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Downloads & Control",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = profile?.email ?: "Manage background updates & permissions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("sign_out_button")
                ) {
                    Text("Sign Out")
                }
            }
        }

        // KPI row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiTile(
                    label = "Managed",
                    value = "${apps.size}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    label = "Updates",
                    value = "$pendingUpdates",
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    label = "Downloads",
                    value = "$totalDownloads",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Publisher Studio quick card
        if (canPublish) {
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.42f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Publisher Studio",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (myPendingCount > 0) {
                                "$myPublishedCount submitted • $myPendingCount pending approval"
                            } else {
                                "$myPublishedCount submitted • Requires admin approval"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onOpenPublish,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("dashboard_open_publish_button")
                    ) {
                        Text("Publish")
                    }
                }
            }
        }
        }

        // Secure Auto-Install Permission Deck
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Secure Auto-Install Permissions",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    PermissionStatusRow(
                        title = "Install Unknown Apps",
                        detail = if (permissionHealth.canRequestInstalls) "Granted for PackageInstaller sessions" else "Required to install managed APKs",
                        granted = permissionHealth.canRequestInstalls,
                        actionLabel = if (permissionHealth.canRequestInstalls) "Review" else "Enable",
                        onAction = onOpenUnknownSources
                    )

                    PermissionStatusRow(
                        title = "Release Notifications",
                        detail = if (permissionHealth.notificationsGranted) "Active for updates & installs" else "Enable to receive update alerts",
                        granted = permissionHealth.notificationsGranted,
                        actionLabel = if (permissionHealth.notificationsGranted) "Test Alert" else "Allow",
                        onAction = {
                            if (permissionHealth.notificationsGranted) {
                                onSendTestNotification()
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    )

                    PermissionStatusRow(
                        title = "Silent Install API (API 31+)",
                        detail = if (permissionHealth.supportsSilentUpdateApi) {
                            "USER_ACTION_NOT_REQUIRED enabled for Goat Store updates"
                        } else {
                            "Android 12+ required for prompt-free self-updates"
                        },
                        granted = permissionHealth.supportsSilentUpdateApi
                    )

                    // Device Owner info
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.04f),
                        cornerRadius = 16.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "System / Device Owner Mode",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                StatusPill(
                                    text = if (permissionHealth.deviceOwnerEnabled) "Active" else "Standard",
                                    containerColor = if (permissionHealth.deviceOwnerEnabled) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    contentColor = if (permissionHealth.deviceOwnerEnabled) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            Text(
                                text = "For zero-prompt silent installs of any app without the system installer UI, provision Goat Store as Device Owner on a managed device:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = deviceOwnerCommand,
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("dpm_command", deviceOwnerCommand))
                                    onMessage("Provisioning command copied.")
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("copy_dpm_command_button")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy Provision Command")
                            }
                        }
                    }
                }
            }
        }

        // Background Automation Settings
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Background Updater & Alerts",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    PrefSwitchRow(
                        title = "Auto-download updates",
                        subtitle = "Schedule periodic background checks via JobScheduler",
                        checked = profile?.autoDownload ?: true,
                        onCheckedChange = { onUpdatePreference(it, null, null, null, null, null, null) }
                    )
                    PrefSwitchRow(
                        title = "Auto-install in background",
                        subtitle = "Commit verified PackageInstaller sessions automatically",
                        checked = profile?.autoInstall ?: false,
                        onCheckedChange = { onUpdatePreference(null, it, null, null, null, null, null) }
                    )
                    PrefSwitchRow(
                        title = "Wi-Fi only",
                        subtitle = "Avoid mobile data for background APK downloads",
                        checked = profile?.wifiOnly ?: true,
                        onCheckedChange = { onUpdatePreference(null, null, it, null, null, null, null) }
                    )
                    PrefSwitchRow(
                        title = "Release push notifications",
                        subtitle = "Alert when a newer versionCode is published",
                        checked = profile?.notifyReleases ?: true,
                        onCheckedChange = { onUpdatePreference(null, null, null, it, null, null, null) }
                    )
                    PrefSwitchRow(
                        title = "Install completion alerts",
                        subtitle = "Notify after background sessions complete",
                        checked = profile?.notifyInstalls ?: true,
                        onCheckedChange = { onUpdatePreference(null, null, null, null, it, null, null) }
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Background check interval",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val current = profile?.checkIntervalMinutes ?: 60L
                        listOf(15L to "15m", 60L to "1h", 360L to "6h").forEach { (mins, label) ->
                            FilterChip(
                                selected = current == mins,
                                onClick = { onUpdatePreference(null, null, null, null, null, null, mins) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // Download Queue
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Download & Install Queue",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                StatusPill(
                    text = "${downloads.size} jobs",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (downloads.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "No download jobs recorded yet. Start an install from the Store tab.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(downloads, key = { it.id }) { record ->
                DownloadJobCard(
                    record = record,
                    onRemove = { onCancelOrDeleteDownload(record) }
                )
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    detail: String,
    granted: Boolean,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
            contentDescription = if (granted) "Granted" else "Action required",
            tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun PrefSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun DownloadJobCard(
    record: DownloadRecord,
    onRemove: () -> Unit
) {
    val status = DownloadStatus.fromRaw(record.status)
    val badgeColor = when (status) {
        DownloadStatus.INSTALLED -> MaterialTheme.colorScheme.primary
        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> MaterialTheme.colorScheme.error
        DownloadStatus.DOWNLOADING, DownloadStatus.VERIFYING, DownloadStatus.INSTALLING -> MaterialTheme.colorScheme.secondary
        DownloadStatus.QUEUED -> MaterialTheme.colorScheme.tertiary
    }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${record.appName} v${record.versionName}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${record.packageName} • ${formatRelativeSeconds(record.updatedAt?.seconds)}",
                        style = MonoBadgeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(
                    text = status.label,
                    containerColor = badgeColor.copy(alpha = 0.16f),
                    contentColor = badgeColor
                )
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cancel or remove download job",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.VERIFYING || status == DownloadStatus.INSTALLING) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (record.progressPercent.toFloat() / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = badgeColor
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${record.progressPercent}% • ${formatBytes(record.bytesDownloaded)} / ${formatBytes(record.totalBytes)}",
                    style = MonoBadgeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (record.errorMessage.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = record.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
