package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.ui.components.ScreenshotPicker
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.ApkInspectionResult
import com.example.model.AppCategory
import com.example.model.ManagedApp
import com.example.model.ReleaseChannel
import com.example.ui.components.GlassCard
import com.example.ui.components.formatBytes
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.MonoCodeStyle
import kotlinx.coroutines.launch

@Composable
fun AdminPublishPanel(
    existingApps: List<ManagedApp>,
    isAdmin: Boolean = true,
    enabled: Boolean = true,
    preselectedApp: ManagedApp? = null,
    onClearPreselected: () -> Unit = {},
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
    onMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var targetAppId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var packageName by remember { mutableStateOf("") }
    var publisherName by remember {
        mutableStateOf(if (isAdmin) ManagedApp.OFFICIAL_PUBLISHER_NAME else "")
    }
    var versionName by remember { mutableStateOf("1.0.0") }
    var versionCodeText by remember { mutableStateOf("1") }
    var minSdkText by remember { mutableStateOf("24") }
    var sizeBytes by remember { mutableStateOf(0L) }
    var category by remember { mutableStateOf(AppCategory.UTILITIES) }
    var channel by remember { mutableStateOf(ReleaseChannel.STABLE) }
    var visibility by remember { mutableStateOf("STORE") }
    var description by remember { mutableStateOf("") }
    var releaseNotes by remember { mutableStateOf("") }
    var apkUrl by remember { mutableStateOf("") }
    var iconUrl by remember { mutableStateOf("") }
    var sha256 by remember { mutableStateOf("") }
    var accentHex by remember { mutableStateOf("#10B981") }
    var forceUpdate by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(preselectedApp?.id) {
        if (preselectedApp != null) {
            targetAppId = preselectedApp.id
            name = preselectedApp.name
            packageName = preselectedApp.packageName
            // Admin publishes always carry the Goat Team® identity, regardless of
            // what an app was previously published under.
            publisherName = if (isAdmin) ManagedApp.OFFICIAL_PUBLISHER_NAME else preselectedApp.publisherName
            category = AppCategory.fromRaw(preselectedApp.category)
            channel = ReleaseChannel.fromRaw(preselectedApp.channel)
            visibility = preselectedApp.visibility
            description = preselectedApp.description
            versionName = preselectedApp.latestVersionName
            versionCodeText = (preselectedApp.latestVersionCode + 1L).toString()
            minSdkText = preselectedApp.minSdk.toString()
            sizeBytes = preselectedApp.sizeBytes
            apkUrl = preselectedApp.apkUrl
            iconUrl = preselectedApp.iconUrl
            sha256 = preselectedApp.sha256
            accentHex = preselectedApp.accentHex.ifBlank { "#10B981" }
            forceUpdate = preselectedApp.forceUpdate
            onClearPreselected()
        }
    }

    val apkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                onInspectApk(uri)
                    .onSuccess { info ->
                        name = info.appName
                        packageName = info.packageName
                        versionName = info.versionName
                        versionCodeText = info.versionCode.toString()
                        minSdkText = info.minSdk.toString()
                        sizeBytes = info.sizeBytes
                        sha256 = info.sha256
                        onMessage("APK inspected: ${info.packageName} v${info.versionName}")
                    }
                    .onFailure {
                        onMessage(it.localizedMessage ?: "Failed to inspect APK.")
                    }
            }
        }
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudUpload,
                        contentDescription = null,
                        tint = if (isAdmin) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (targetAppId == null) "Publish New App" else "Push App Update",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                OutlinedButton(
                    onClick = { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*")) },
                    enabled = enabled,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("admin_pick_apk_button")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Choose APK")
                }
            }

            if (!isAdmin) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f),
                    backgroundColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.05f),
                    cornerRadius = 14.dp
                ) {
                    Text(
                        text = "Admin approval required: new uploads and updates stay private as Pending Review until an admin approves them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (existingApps.isNotEmpty()) {
                Text(
                    text = "Update existing app or create new:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                androidx.compose.foundation.lazy.LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        FilterChip(
                            selected = targetAppId == null,
                            onClick = {
                                targetAppId = null
                                name = ""
                                packageName = ""
                                publisherName = ""
                                versionName = "1.0.0"
                                versionCodeText = "1"
                                description = ""
                                releaseNotes = ""
                                apkUrl = ""
                                iconUrl = ""
                                sha256 = ""
                                sizeBytes = 0L
                                forceUpdate = false
                            },
                            label = { Text("+ New") }
                        )
                    }
                    items(existingApps.size) { index ->
                        val app = existingApps[index]
                        FilterChip(
                            selected = targetAppId == app.id,
                            onClick = {
                                targetAppId = app.id
                                name = app.name
                                packageName = app.packageName
                                publisherName = app.publisherName
                                category = AppCategory.fromRaw(app.category)
                                channel = ReleaseChannel.fromRaw(app.channel)
                                visibility = app.visibility
                                description = app.description
                                versionName = app.latestVersionName
                                versionCodeText = (app.latestVersionCode + 1L).toString()
                                minSdkText = app.minSdk.toString()
                                sizeBytes = app.sizeBytes
                                apkUrl = app.apkUrl
                                iconUrl = app.iconUrl
                                sha256 = app.sha256
                                accentHex = app.accentHex.ifBlank { "#10B981" }
                                forceUpdate = app.forceUpdate
                            },
                            label = { Text(app.name.take(14)) }
                        )
                    }
                }
            }

            com.example.ui.components.IconPicker(
                appName = name,
                accentHex = accentHex,
                icon = iconUrl,
                enabled = enabled,
                onPicked = { iconUrl = it },
                onError = onMessage
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("App Name") },
                singleLine = true,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag("admin_app_name_input")
            )
            OutlinedTextField(
                value = packageName,
                onValueChange = { packageName = it },
                label = { Text("Package Name (e.g. com.goat.app)") },
                singleLine = true,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag("admin_pkg_input")
            )
            OutlinedTextField(
                value = publisherName,
                onValueChange = { publisherName = it },
                label = {
                    Text(if (isAdmin) "Publisher (locked to Goat Team®)" else "Publisher / Developer Name (optional)")
                },
                singleLine = true,
                enabled = enabled && !isAdmin,
                supportingText = {
                    if (isAdmin) {
                        Text(
                            "Apps published from the admin dashboard always show as Goat Team®.",
                            style = MonoBadgeStyle
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = versionName,
                    onValueChange = { versionName = it },
                    label = { Text("Version Name") },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = versionCodeText,
                    onValueChange = { versionCodeText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Code") },
                    singleLine = true,
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.7f)
                )
                OutlinedTextField(
                    value = minSdkText,
                    onValueChange = { minSdkText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Min SDK") },
                    singleLine = true,
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.7f)
                )
            }

            Text("Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AppCategory.entries.size) { i ->
                    val cat = AppCategory.entries[i]
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        enabled = enabled,
                        label = { Text(cat.label) }
                    )
                }
            }

            Text("Channel", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ReleaseChannel.entries.forEach { ch ->
                    FilterChip(
                        selected = channel == ch,
                        onClick = {
                            channel = ch
                            accentHex = when (ch) {
                                ReleaseChannel.STABLE -> "#10B981"
                                ReleaseChannel.BETA -> "#38BDF8"
                                ReleaseChannel.INTERNAL -> "#F59E0B"
                            }
                        },
                        enabled = enabled,
                        label = { Text(ch.label) }
                    )
                }
            }

            if (isAdmin) {
                Text("Visibility", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("STORE" to "Public Store", "ADMIN_ONLY" to "Admin Draft").forEach { (key, lbl) ->
                        FilterChip(
                            selected = visibility == key,
                            onClick = { visibility = key },
                            enabled = enabled,
                            label = { Text(lbl) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = apkUrl,
                onValueChange = { apkUrl = it },
                label = { Text("Download link (leave empty to upload)") },
                singleLine = true,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = sha256,
                onValueChange = { sha256 = it },
                label = { Text("SHA-256 Checksum (auto-filled by Choose APK)") },
                singleLine = true,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            )
            if (sizeBytes > 0L) {
                Text(
                    text = "Detected binary size: ${formatBytes(sizeBytes)}",
                    style = MonoBadgeStyle,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Short Description") },
                maxLines = 3,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = releaseNotes,
                onValueChange = { releaseNotes = it },
                label = { Text("Release Notes / Changelog") },
                minLines = 2,
                maxLines = 4,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            )

            if (isAdmin) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Force Update Required", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = forceUpdate, onCheckedChange = { forceUpdate = it }, enabled = enabled)
                }
            }

            ScreenshotPicker(enabled = enabled)

            Button(
                onClick = {
                    if (iconUrl.isBlank()) {
                        onMessage("Add an app icon first.")
                        return@Button
                    }
                    val effectiveVis = if (isAdmin) visibility else "PENDING_REVIEW"
                    val effectiveForce = if (isAdmin) forceUpdate else false
                    onPublish(
                        targetAppId,
                        name,
                        packageName,
                        category.name,
                        channel.name,
                        effectiveVis,
                        description,
                        versionName,
                        versionCodeText.toLongOrNull() ?: 1L,
                        minSdkText.toLongOrNull() ?: 24L,
                        sizeBytes,
                        releaseNotes,
                        apkUrl,
                        sha256,
                        accentHex,
                        effectiveForce,
                        publisherName,
                        iconUrl
                    )
                    if (targetAppId == null) {
                        name = ""
                        packageName = ""
                        publisherName = ""
                        description = ""
                        releaseNotes = ""
                        apkUrl = ""
                        iconUrl = ""
                        sha256 = ""
                        sizeBytes = 0L
                    }
                },
                enabled = enabled && name.isNotBlank() && packageName.isNotBlank() && versionName.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("admin_publish_submit_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isAdmin) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    contentColor = if (isAdmin) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    when {
                        !isAdmin && targetAppId == null -> "Submit for Review"
                        !isAdmin -> "Submit Update for Review"
                        targetAppId == null -> "Publish App Release"
                        else -> "Ship New Version"
                    }
                )
            }
        }
    }
}

@Composable
fun AdminVaultSettingsPanel(
    deviceOwnerCommand: String,
    onRotatePasscode: (String, String) -> Unit,
    onLockVault: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var newCode by remember { mutableStateOf("") }
    var confirmCode by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Rotate Admin Vault Passcode",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Text(
                    text = "Passcodes are salted and hashed with PBKDF2-HMAC-SHA256 (120,000 iterations) before saving to Firestore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = newCode,
                    onValueChange = { newCode = it },
                    label = { Text("New Passcode (min 6 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmCode,
                    onValueChange = { confirmCode = it },
                    label = { Text("Confirm Passcode") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onRotatePasscode(newCode, confirmCode)
                            newCode = ""
                            confirmCode = ""
                        },
                        enabled = newCode.length >= 6 && confirmCode.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Rotate Passcode")
                    }
                    OutlinedButton(onClick = onLockVault) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Lock Now")
                    }
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Enterprise Silent Install Command", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = deviceOwnerCommand,
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.secondary
                )
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("dpm_command", deviceOwnerCommand))
                        onMessage("Copied Device Owner command.")
                    }
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Command")
                }
            }
        }
    }
}
