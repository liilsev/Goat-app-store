package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ApkInspectionResult
import com.example.model.ManagedApp
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.AppMonogramAvatar
import com.example.ui.components.EmptyArtworkCard
import com.example.ui.components.GlassCard
import com.example.ui.components.KpiTile
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoBadgeStyle
import kotlinx.coroutines.launch

@Composable
fun PublisherStudioScreen(
    appsState: UiState<List<ManagedApp>>,
    currentUid: String,
    isAdmin: Boolean,
    profile: UserProfile?,
    onInspectApk: suspend (Uri) -> Result<ApkInspectionResult>,
    onPublish: (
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
        publisherNameOverride: String,
        iconUrl: String
    ) -> Unit,
    onSelectApp: (ManagedApp) -> Unit,
    onDeleteApp: (ManagedApp) -> Unit,
    onMessage: (String) -> Unit
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var preselectedApp by remember { mutableStateOf<ManagedApp?>(null) }
    var pendingDeleteApp by remember { mutableStateOf<ManagedApp?>(null) }

    val allApps = (appsState as? UiState.Success)?.data ?: emptyList()
    val myApps = remember(allApps, currentUid, isAdmin) {
        if (currentUid.isBlank()) emptyList()
        else allApps.filter { it.ownerUid == currentUid }
    }
    val totalMyDownloads = myApps.sumOf { it.downloadCount }
    val pendingCount = myApps.count { it.visibility == "PENDING_REVIEW" }
    val approvedCount = myApps.count { it.visibility == "STORE" }
    val isSuspended = profile?.accountStatus == "SUSPENDED"

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Publisher Studio",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Submit apps for admin approval before they go live in the Store",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (isSuspended) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Block,
                            contentDescription = "Suspended",
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Publishing is paused because your account is currently suspended.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // KPI Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiTile(
                    label = "My Apps",
                    value = "${myApps.size}",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    label = "Pending",
                    value = "$pendingCount",
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    label = "Live",
                    value = "$approvedCount",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Shared publish form
        item {
            AdminPublishPanel(
                existingApps = myApps,
                isAdmin = isAdmin,
                enabled = !isSuspended,
                preselectedApp = preselectedApp,
                onClearPreselected = { preselectedApp = null },
                onInspectApk = onInspectApk,
                onPublish = onPublish,
                onMessage = onMessage
            )
        }

        // My Published Apps list
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "My Published Apps",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                StatusPill(
                    text = "${myApps.size} total • $totalMyDownloads dl",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        if (myApps.isEmpty()) {
            item {
                EmptyArtworkCard(
                    title = "No submissions yet",
                    message = "Inspect a local APK above or enter your app details to submit your first release for admin approval."
                )
            }
        } else {
            items(myApps, key = { it.id }) { app ->
                val (statusLabel, statusBg, statusFg) = when (app.visibility) {
                    "PENDING_REVIEW" -> Triple(
                        "Pending Review",
                        MaterialTheme.colorScheme.tertiaryContainer,
                        MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    "REJECTED" -> Triple(
                        "Rejected",
                        MaterialTheme.colorScheme.errorContainer,
                        MaterialTheme.colorScheme.onErrorContainer
                    )
                    "BANNED" -> Triple(
                        "Banned",
                        MaterialTheme.colorScheme.errorContainer,
                        MaterialTheme.colorScheme.onErrorContainer
                    )
                    "ADMIN_ONLY" -> Triple(
                        "Draft",
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> Triple(
                        "Approved",
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectApp(app) }
                        .testTag("my_published_app_${app.packageName}"),
                    borderColor = when (app.visibility) {
                        "PENDING_REVIEW" -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
                        "REJECTED" -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                        else -> androidx.compose.ui.graphics.Color.White.copy(alpha = 0.22f)
                    }
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppMonogramAvatar(
                                appName = app.name,
                                accentHex = app.accentHex,
                                size = 48.dp,
                                iconUrl = app.iconUrl
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = app.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    StatusPill(
                                        text = statusLabel,
                                        containerColor = statusBg,
                                        contentColor = statusFg
                                    )
                                }
                                Text(
                                    text = "v${app.latestVersionName} (${app.latestVersionCode}) • ${app.downloadCount} dl",
                                    style = MonoBadgeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    preselectedApp = app
                                    scope.launch { listState.animateScrollToItem(2) }
                                },
                                enabled = !isSuspended && app.visibility != "BANNED"
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit or resubmit ${app.name}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { pendingDeleteApp = app },
                                enabled = !isSuspended && app.visibility != "BANNED"
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Remove ${app.name}",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        if (app.visibility == "REJECTED" && app.reviewNote.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Admin note: ${app.reviewNote}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    val confirmTarget = pendingDeleteApp
    if (confirmTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteApp = null },
            title = { Text("Remove ${confirmTarget.name}?") },
            text = { Text("This deletes the app listing from Goat Store. You can always re-publish it later.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteApp(confirmTarget)
                        pendingDeleteApp = null
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteApp = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
