package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.DownloadRecord
import com.example.model.InstalledPackageState
import com.example.model.ManagedApp
import com.example.model.PermissionHealth
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.GlassCard
import com.example.ui.theme.GlassBodyTint

/** The Account tab: who is signed in, publishing, permissions and update settings. */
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
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onRefreshPermissions()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                "Account",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        item { accountCard() }

        if (canPublish) {
            item {
                Panel("Publisher Studio", background = MaterialTheme.colorScheme.tertiaryContainer) {
                    Text(
                        "$myPublishedCount submitted · $myPendingCount waiting for approval",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Button(onClick = onOpenPublish, modifier = Modifier.testTag("dashboard_open_publish_button")) {
                        Text("Upload an app")
                    }
                }
            }
        }

        if (!permissionHealth.canRequestInstalls || !permissionHealth.notificationsGranted) {
            item {
                Panel("Finish setup") {
                    if (!permissionHealth.canRequestInstalls) {
                        OutlinedButton(onClick = onOpenUnknownSources) { Text("Allow installing apps") }
                    }
                    if (!permissionHealth.notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        OutlinedButton(onClick = { notifications.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                            Text("Allow notifications")
                        }
                    }
                }
            }
        }

        item {
            Panel("Updates") {
                Setting("Check for updates", profile?.autoDownload ?: true) {
                    onUpdatePreference(it, null, null, null, null, null, null)
                }
                Setting("Only on Wi-Fi", profile?.wifiOnly ?: true) {
                    onUpdatePreference(null, null, it, null, null, null, null)
                }
                Setting("Notify me about new versions", profile?.notifyReleases ?: true) {
                    onUpdatePreference(null, null, null, it, null, null, null)
                }
                Text("How often", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15L to "15 min", 60L to "1 hour", 360L to "6 hours", 1440L to "Daily").forEach { (minutes, label) ->
                        FilterChip(
                            selected = (profile?.checkIntervalMinutes ?: 60L) == minutes,
                            onClick = { onUpdatePreference(null, null, null, null, null, null, minutes) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
            ) { Text("Sign out") }
        }
    }
}

@Composable
private fun Panel(title: String, background: Color? = null, content: @Composable () -> Unit) {
    GlassCard(modifier = Modifier.fillMaxWidth(), backgroundColor = background ?: GlassBodyTint) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            content()
        }
    }
}

@Composable
private fun Setting(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
