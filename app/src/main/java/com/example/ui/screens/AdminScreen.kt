package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AdminGrant
import com.example.model.AdminSubTab
import com.example.model.AnalyticsEvent
import com.example.model.ApkInspectionResult
import com.example.model.CrashReport
import com.example.model.CrashStatus
import com.example.model.ManagedApp
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.GlassCard
import com.example.ui.components.HorizontalBarRow
import com.example.ui.components.KpiTile
import com.example.ui.components.StatusPill
import com.example.ui.components.formatRelativeSeconds
import com.example.ui.theme.MonoBadgeStyle
import com.example.viewmodel.AdminVaultState

@Composable
fun AdminScreen(
    vaultState: AdminVaultState,
    appsState: UiState<List<ManagedApp>>,
    users: List<UserProfile>,
    adminGrants: List<AdminGrant>,
    crashesState: UiState<List<CrashReport>>,
    analyticsState: UiState<List<AnalyticsEvent>>,
    deviceOwnerCommand: String,
    onSetupOrRotateVault: (String, String) -> Unit,
    onUnlockVault: (String) -> Unit,
    onLockVault: () -> Unit,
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
    onSetUserSuspended: (String, Boolean) -> Unit,
    onSetUserAdminRole: (String, String, Boolean) -> Unit,
    onUpdateCrashStatus: (String, CrashStatus) -> Unit,
    onDeleteCrashReport: (String) -> Unit,
    onApproveApp: (ManagedApp) -> Unit = {},
    onRejectApp: (ManagedApp, String) -> Unit = { _, _ -> },
    onMessage: (String) -> Unit,
    publisherRequests: @Composable () -> Unit = {},
    myUid: String = "",
    onRemoveUser: (String) -> Unit = {}
) {
    val previewBanner = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_admin_vault_banner)
    } else null

    if (vaultState.loading) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.tertiary)
        }
        return
    }

    if (!vaultState.isAdminUser) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = "Restricted",
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Admin Access Required",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Sign in with the verified owner account or an admin account granted in Firestore to open the Goat Store Admin Console.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    if (!vaultState.unlocked) {
        AdminVaultGate(
            hasPasscode = vaultState.hasVaultPasscode,
            errorMessage = vaultState.errorMessage,
            onSetup = onSetupOrRotateVault,
            onUnlock = onUnlockVault
        )
        return
    }

    var activeTab by remember { mutableStateOf(AdminSubTab.REVIEWS) }
    var expandedCrashId by remember { mutableStateOf<String?>(null) }
    var pendingRejectApp by remember { mutableStateOf<ManagedApp?>(null) }
    var rejectReason by remember { mutableStateOf("") }
    val apps = (appsState as? UiState.Success)?.data ?: emptyList()
    val pendingReviewApps = remember(apps) { apps.filter { it.visibility == "PENDING_REVIEW" } }
    val rejectedApps = remember(apps) { apps.filter { it.visibility == "REJECTED" || it.visibility == "BANNED" } }
    val crashes = (crashesState as? UiState.Success)?.data ?: emptyList()
    val events = (analyticsState as? UiState.Success)?.data ?: emptyList()
    val adminUidSet = remember(adminGrants) { adminGrants.map { it.id }.toSet() }

    var banTarget by remember { mutableStateOf<UserProfile?>(null) }
    var removeTarget by remember { mutableStateOf<UserProfile?>(null) }
    banTarget?.let { user ->
        ConfirmAdminAction(
            title = "Ban ${user.displayName.ifBlank { user.email }}?",
            text = "They are locked out of the store and their apps are banned.",
            action = "Ban",
            onConfirm = { onSetUserSuspended(user.userId.ifBlank { user.id }, true) },
            onDismiss = { banTarget = null },
        )
    }
    removeTarget?.let { user ->
        ConfirmAdminAction(
            title = "Remove ${user.displayName.ifBlank { user.email }}?",
            text = "Their apps and publisher access are deleted. This can't be undone.",
            action = "Remove",
            onConfirm = { onRemoveUser(user.userId.ifBlank { user.id }) },
            onDismiss = { removeTarget = null },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { publisherRequests() }

        // Admin Header Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(24.dp))
            ) {
                AsyncImage(
                    model = R.drawable.img_admin_vault_banner,
                    contentDescription = "Admin Vault telemetry banner",
                    placeholder = previewBanner,
                    error = previewBanner,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xEE0A0F14), Color(0xAA0A0F14), Color(0x330A0F14))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = "Vault Unlocked",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        IconButton(
                            onClick = onLockVault,
                            modifier = Modifier.testTag("admin_lock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Lock Admin Vault",
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Admin Console",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${pendingReviewApps.size} pending  •  ${users.size} users  •  ${crashes.count { it.status == "OPEN" }} logs",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Sub-tabs
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AdminSubTab.entries) { tab ->
                    val label = if (tab == AdminSubTab.REVIEWS && pendingReviewApps.isNotEmpty()) {
                        "${tab.label} (${pendingReviewApps.size})"
                    } else {
                        tab.label
                    }
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(label) },
                        modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }

        when (activeTab) {
            AdminSubTab.REVIEWS -> {
                if (pendingReviewApps.isEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "No apps waiting for approval",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "New user uploads and updates will appear here for review before going live in the Store.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(pendingReviewApps, key = { "rev_${it.id}" }) { app ->
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_review_card_${app.packageName}"),
                            borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${app.name} v${app.latestVersionName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "by ${app.publisherName.ifBlank { "Publisher" }} • ${app.packageName}",
                                            style = MonoBadgeStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    StatusPill(
                                        text = "Pending",
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                                if (app.description.isNotBlank()) {
                                    Text(
                                        text = app.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (app.apkUrl.isNotBlank()) {
                                    Text(
                                        text = "APK: ${app.apkUrl}",
                                        style = MonoBadgeStyle,
                                        color = MaterialTheme.colorScheme.secondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (app.sha256.isNotBlank()) {
                                    Text(
                                        text = "SHA-256: ${app.sha256.take(24)}…",
                                        style = MonoBadgeStyle,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onApproveApp(app) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_approve_${app.packageName}")
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Approve")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            pendingRejectApp = app
                                            rejectReason = ""
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_reject_${app.packageName}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Block,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Reject", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
                if (rejectedApps.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Rejected and banned (${rejectedApps.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    items(rejectedApps, key = { "rej_${it.id}" }) { app ->
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${app.name} v${app.latestVersionName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (app.reviewNote.isNotBlank()) {
                                        Text(
                                            text = app.reviewNote,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                // A banned app has to be unbanned (from its page) before approval.
                                if (app.visibility == "BANNED") {
                                    Text("Banned", color = MaterialTheme.colorScheme.error)
                                } else {
                                    TextButton(onClick = { onApproveApp(app) }) { Text("Approve") }
                                }
                            }
                        }
                    }
                }
            }

            AdminSubTab.PUBLISH -> {
                item {
                    AdminPublishPanel(
                        existingApps = apps,
                        isAdmin = true,
                        onInspectApk = onInspectApk,
                        onPublish = onPublish,
                        onMessage = onMessage
                    )
                }
            }

            AdminSubTab.USERS -> {
                items(users, key = { it.userId.ifBlank { it.id } }) { user ->
                    val uid = user.userId.ifBlank { user.id }
                    val isGrantedAdmin = uid in adminUidSet
                    val isSuspended = user.accountStatus == "SUSPENDED"
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.displayName.ifBlank { "Unnamed User" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = user.email,
                                        style = MonoBadgeStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${user.deviceModel} • Active ${formatRelativeSeconds(user.lastActiveAt?.seconds)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    text = if (isSuspended) "Banned" else if (isGrantedAdmin) "Admin" else "User",
                                    containerColor = when {
                                        isSuspended -> MaterialTheme.colorScheme.errorContainer
                                        isGrantedAdmin -> MaterialTheme.colorScheme.tertiaryContainer
                                        else -> MaterialTheme.colorScheme.primaryContainer
                                    },
                                    contentColor = when {
                                        isSuspended -> MaterialTheme.colorScheme.onErrorContainer
                                        isGrantedAdmin -> MaterialTheme.colorScheme.onTertiaryContainer
                                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onSetUserAdminRole(uid, user.email, !isGrantedAdmin) },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isGrantedAdmin) "Revoke Admin" else "Make Admin")
                                }
                                TextButton(
                                    onClick = {
                                        if (isSuspended) onSetUserSuspended(uid, false) else banTarget = user
                                    },
                                    enabled = uid != myUid
                                ) {
                                    Icon(
                                        if (isSuspended) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (isSuspended) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        if (isSuspended) "Unban" else "Ban",
                                        color = if (isSuspended) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            if (uid != myUid) {
                                TextButton(onClick = { removeTarget = user }) {
                                    Text("Remove user and their apps", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }

            AdminSubTab.ANALYTICS -> {
                item {
                    val dau = events.filter { it.eventType == "SESSION_ACTIVE" }.map { it.userId }.distinct().size
                    val totalDl = apps.sumOf { it.downloadCount }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiTile("Total Users", "${users.size}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        KpiTile("Active Users", "$dau", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                        KpiTile("Downloads", "$totalDl", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                    }
                }
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Channel Adoption", style = MaterialTheme.typography.titleMedium)
                            val total = apps.size.coerceAtLeast(1).toFloat()
                            listOf("STABLE", "BETA", "INTERNAL").forEach { ch ->
                                val count = apps.count { it.channel == ch }
                                HorizontalBarRow(
                                    label = ch,
                                    valueText = "$count apps",
                                    fraction = count / total,
                                    color = when (ch) {
                                        "STABLE" -> MaterialTheme.colorScheme.primary
                                        "BETA" -> MaterialTheme.colorScheme.secondary
                                        else -> MaterialTheme.colorScheme.tertiary
                                    }
                                )
                            }
                        }
                    }
                }
            }

            AdminSubTab.LOGS -> {
                if (crashes.isEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "No error logs in queue.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(crashes, key = { it.id }) { report ->
                        CrashReportCard(
                            report = report,
                            expanded = expandedCrashId == report.id,
                            onClick = { expandedCrashId = if (expandedCrashId == report.id) null else report.id },
                            trailingActions = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        CrashStatus.entries.forEach { st ->
                                            FilterChip(
                                                selected = report.status == st.name,
                                                onClick = { onUpdateCrashStatus(report.id, st) },
                                                label = { Text(st.label) }
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onDeleteCrashReport(report.id) }) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "Delete error log",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            }

            AdminSubTab.VAULT -> {
                item {
                    AdminVaultSettingsPanel(
                        deviceOwnerCommand = deviceOwnerCommand,
                        onRotatePasscode = onSetupOrRotateVault,
                        onLockVault = onLockVault,
                        onMessage = onMessage
                    )
                }
            }
        }
    }

    val rejectTarget = pendingRejectApp
    if (rejectTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingRejectApp = null },
            title = { Text("Reject ${rejectTarget.name}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Optionally tell the publisher what needs to be fixed before resubmitting.")
                    OutlinedTextField(
                        value = rejectReason,
                        onValueChange = { rejectReason = it },
                        label = { Text("Reason (optional)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRejectApp(rejectTarget, rejectReason)
                        pendingRejectApp = null
                        rejectReason = ""
                    }
                ) {
                    Text("Reject", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRejectApp = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AdminVaultGate(
    hasPasscode: Boolean,
    errorMessage: String?,
    onSetup: (String, String) -> Unit,
    onUnlock: (String) -> Unit
) {
    var passcode by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val previewBanner = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_admin_vault_banner)
    } else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(24.dp))
                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(24.dp))
        ) {
            AsyncImage(
                model = R.drawable.img_admin_vault_banner,
                contentDescription = "Admin Vault security backdrop",
                placeholder = previewBanner,
                error = previewBanner,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x990A0F14)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Locked",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(44.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (hasPasscode) "Unlock Admin Vault" else "Set Admin Vault Passcode",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (hasPasscode) {
                        "Enter your vault passcode to manage users, review error logs, and publish updates."
                    } else {
                        "First-run setup: create your Admin Vault passcode (minimum 6 characters). Only a salted PBKDF2 hash is stored in Firestore."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = passcode,
                    onValueChange = { passcode = it },
                    label = { Text("Vault Passcode") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_vault_passcode_input")
                )
                if (!hasPasscode) {
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { confirm = it },
                        label = { Text("Confirm Passcode") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_vault_confirm_input")
                    )
                }
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Button(
                    onClick = {
                        if (hasPasscode) {
                            onUnlock(passcode)
                            passcode = ""
                        } else {
                            onSetup(passcode, confirm)
                        }
                    },
                    enabled = passcode.isNotBlank() && (hasPasscode || confirm.isNotBlank()),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("admin_vault_submit_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    )
                ) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (hasPasscode) "Unlock Console" else "Create & Unlock")
                }
            }
        }
    }
}

@Composable
private fun ConfirmAdminAction(title: String, text: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) { Text(action, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
