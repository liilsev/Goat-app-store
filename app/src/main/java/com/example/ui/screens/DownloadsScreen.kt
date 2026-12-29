package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import com.example.model.InstalledPackageState
import com.example.model.ManagedApp
import com.example.model.UiState
import com.example.ui.components.AppMonogramAvatar
import com.example.ui.components.EmptyArtworkCard
import com.example.ui.components.GlassCard
import com.example.ui.components.KpiTile
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytes
import com.example.ui.components.formatRelativeSeconds
import com.example.ui.theme.MonoBadgeStyle

private enum class DownloadFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    INSTALLED("Installed"),
    FAILED("Failed")
}

@Composable
fun DownloadsScreen(
    appsState: UiState<List<ManagedApp>>,
    downloadsState: UiState<List<DownloadRecord>>,
    installedMap: Map<String, InstalledPackageState>,
    onRetryOrUpdateApp: (ManagedApp) -> Unit,
    onCancelOrDelete: (DownloadRecord) -> Unit,
    onOpenStore: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf(DownloadFilter.ALL) }

    val apps = (appsState as? UiState.Success)?.data ?: emptyList()
    val appsById = remember(apps) { apps.associateBy { it.id } }
    val allDownloads = (downloadsState as? UiState.Success)?.data ?: emptyList()

    val activeJobs = remember(allDownloads) {
        allDownloads.filter {
            it.status == DownloadStatus.QUEUED.name ||
                it.status == DownloadStatus.DOWNLOADING.name ||
                it.status == DownloadStatus.VERIFYING.name ||
                it.status == DownloadStatus.INSTALLING.name
        }
    }
    val completedJobs = remember(allDownloads) {
        allDownloads.filter { it.status == DownloadStatus.INSTALLED.name }
    }
    val failedJobs = remember(allDownloads) {
        allDownloads.filter {
            it.status == DownloadStatus.FAILED.name || it.status == DownloadStatus.CANCELLED.name
        }
    }

    val filteredJobs = remember(selectedFilter, allDownloads, activeJobs, completedJobs, failedJobs) {
        when (selectedFilter) {
            DownloadFilter.ALL -> allDownloads
            DownloadFilter.ACTIVE -> activeJobs
            DownloadFilter.INSTALLED -> completedJobs
            DownloadFilter.FAILED -> failedJobs
        }
    }

    val updatesReadyApps = remember(apps, installedMap) {
        apps.filter { app ->
            val inst = installedMap[app.packageName]
            inst != null && app.latestVersionCode > inst.versionCode
        }
    }

    val installedCatalogApps = remember(apps, installedMap) {
        apps.filter { installedMap.containsKey(it.packageName) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Downloads",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Active transfers, history & ready updates",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (completedJobs.isNotEmpty() || failedJobs.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            (completedJobs + failedJobs).forEach(onCancelOrDelete)
                        },
                        modifier = Modifier.testTag("downloads_clear_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear")
                    }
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
                    label = "Active",
                    value = "${activeJobs.size}",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    label = "Installed",
                    value = "${completedJobs.size}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    label = "Updates",
                    value = "${updatesReadyApps.size}",
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Available Updates quick deck
        if (updatesReadyApps.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Updates Ready",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    StatusPill(
                        text = "${updatesReadyApps.size} pending",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
            items(updatesReadyApps, key = { "upd_${it.id}" }) { app ->
                val inst = installedMap[app.packageName]
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.42f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppMonogramAvatar(
                            appName = app.name,
                            accentHex = app.accentHex,
                            size = 44.dp,
                            iconUrl = app.iconUrl
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "v${inst?.versionName ?: "?"} → v${app.latestVersionName} • ${formatBytes(app.sizeBytes)}",
                                style = MonoBadgeStyle,
                                color = MaterialTheme.colorScheme.tertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { onRetryOrUpdateApp(app) },
                            enabled = app.apkUrl.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("downloads_update_${app.packageName}")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Update")
                        }
                    }
                }
            }
        }

        // Filter chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DownloadFilter.entries) { filter ->
                    val selected = selectedFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("downloads_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        // Jobs list
        if (filteredJobs.isEmpty()) {
            item {
                EmptyArtworkCard(
                    title = if (allDownloads.isEmpty()) "No downloads yet" else "No ${selectedFilter.label.lowercase()} downloads",
                    message = if (allDownloads.isEmpty()) {
                        "Apps you install or update from Goat Store will appear here with live progress and history."
                    } else {
                        "Switch filters above to view other download activity."
                    },
                    action = if (allDownloads.isEmpty()) {
                        {
                            OutlinedButton(
                                onClick = onOpenStore,
                                modifier = Modifier.testTag("downloads_browse_store_button")
                            ) {
                                Text("Browse Store")
                            }
                        }
                    } else null
                )
            }
        } else {
            items(filteredJobs, key = { it.id }) { record ->
                val retryApp = appsById[record.appId]
                DownloadEntryCard(
                    record = record,
                    canRetry = retryApp != null && retryApp.apkUrl.isNotBlank() &&
                        (record.status == DownloadStatus.FAILED.name || record.status == DownloadStatus.CANCELLED.name),
                    onRetry = { if (retryApp != null) onRetryOrUpdateApp(retryApp) },
                    onCancelOrDelete = { onCancelOrDelete(record) }
                )
            }
        }

        // Installed catalog apps section
        if (installedCatalogApps.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Installed on This Device",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(installedCatalogApps, key = { "inst_${it.id}" }) { app ->
                val inst = installedMap[app.packageName]
                val upToDate = inst != null && app.latestVersionCode <= inst.versionCode
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppMonogramAvatar(
                            appName = app.name,
                            accentHex = app.accentHex,
                            size = 40.dp,
                            iconUrl = app.iconUrl
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Installed v${inst?.versionName ?: "?"} (${inst?.versionCode ?: 0})",
                                style = MonoBadgeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (upToDate) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Up to date",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            StatusPill(
                                text = "v${app.latestVersionName}",
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadEntryCard(
    record: DownloadRecord,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onCancelOrDelete: () -> Unit
) {
    val status = DownloadStatus.fromRaw(record.status)
    val accent = when (status) {
        DownloadStatus.INSTALLED -> MaterialTheme.colorScheme.primary
        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> MaterialTheme.colorScheme.error
        DownloadStatus.DOWNLOADING, DownloadStatus.VERIFYING, DownloadStatus.INSTALLING -> MaterialTheme.colorScheme.secondary
        DownloadStatus.QUEUED -> MaterialTheme.colorScheme.tertiary
    }
    val showProgress = status == DownloadStatus.DOWNLOADING ||
        status == DownloadStatus.VERIFYING ||
        status == DownloadStatus.INSTALLING

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = accent.copy(alpha = 0.35f)
    ) {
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
                Spacer(modifier = Modifier.width(6.dp))
                StatusPill(
                    text = status.label,
                    containerColor = accent.copy(alpha = 0.16f),
                    contentColor = accent
                )
                if (canRetry) {
                    IconButton(onClick = onRetry) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Retry download",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(onClick = onCancelOrDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cancel or remove download",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (showProgress) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (record.progressPercent.toFloat() / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = accent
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
