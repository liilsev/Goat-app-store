package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.InstalledPackageState
import com.example.model.ManagedApp
import com.example.model.ReleaseChannel
import com.example.model.UiState
import com.example.ui.components.AppMonogramAvatar
import com.example.ui.components.EmptyArtworkCard
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytes
import com.example.ui.theme.MonoBadgeStyle

@Composable
fun StoreScreen(
    appsState: UiState<List<ManagedApp>>,
    installedMap: Map<String, InstalledPackageState>,
    isAdmin: Boolean,
    currentUid: String = "",
    onRefresh: () -> Unit,
    onSelectApp: (ManagedApp) -> Unit,
    onInstallClick: (ManagedApp) -> Unit,
    onOpenAdmin: () -> Unit,
    onOpenPublish: () -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedChannel by remember { mutableStateOf<String>("ALL") }

    val previewBanner = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_goat_hero_banner)
    } else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Banner inside clear glass rim
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(24.dp)
                    )
            ) {
                AsyncImage(
                    model = R.drawable.img_goat_hero_banner,
                    contentDescription = "Goat Store release hub banner",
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
                                listOf(
                                    Color(0xB8050C14),
                                    Color(0x6E050C14),
                                    Color(0x14050C14)
                                )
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
                            text = if (isAdmin) "Admin Mode" else "Store Verified",
                            containerColor = if (isAdmin) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = if (isAdmin) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("store_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh installed app status",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    val totalApps = (appsState as? UiState.Success)?.data?.size ?: 0
                    val updatesAvailable = (appsState as? UiState.Success)?.data?.count { app ->
                        val inst = installedMap[app.packageName]
                        inst != null && app.latestVersionCode > inst.versionCode
                    } ?: 0

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.Image(
                            painter = painterResource(R.drawable.ic_goat_store_fg),
                            contentDescription = "Goat Store logo",
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    1.dp,
                                    Color.White.copy(alpha = 0.35f),
                                    RoundedCornerShape(14.dp)
                                ),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Goat Store",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "$totalApps managed apps  •  $updatesAvailable updates ready",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Search
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("store_search_input"),
                placeholder = { Text("Search apps or package names") },
                singleLine = true,
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White.copy(alpha = 0.10f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
                )
            )
        }

        // Channel filter chips
        item {
            val channels = listOf("ALL" to "All") + ReleaseChannel.entries.map { it.name to it.label }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(channels) { (key, label) ->
                    val selected = selectedChannel == key
                    FilterChip(
                        selected = selected,
                        onClick = { selectedChannel = key },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("filter_channel_${key.lowercase()}")
                    )
                }
            }
        }

        // Catalog content
        when (appsState) {
            UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            is UiState.Error -> {
                item {
                    EmptyArtworkCard(
                        title = "Catalog unavailable",
                        message = appsState.message,
                        action = {
                            OutlinedButton(onClick = onRefresh) {
                                Text("Retry")
                            }
                        }
                    )
                }
            }

            is UiState.Success -> {
                val filtered = appsState.data.filter { app ->
                    val matchesChannel = selectedChannel == "ALL" || app.channel.equals(selectedChannel, true)
                    val q = searchQuery.trim()
                    val matchesQuery = q.isEmpty() ||
                        app.name.contains(q, ignoreCase = true) ||
                        app.packageName.contains(q, ignoreCase = true) ||
                        app.category.contains(q, ignoreCase = true)
                    matchesChannel && matchesQuery
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyArtworkCard(
                            title = if (appsState.data.isEmpty()) "No apps published yet" else "No matching releases",
                            message = if (appsState.data.isEmpty()) {
                                "Publish your first app release via APK or HTTPS download link."
                            } else {
                                "Try clearing your search or switching release channel."
                            },
                            action = if (appsState.data.isEmpty()) {
                                {
                                    Button(
                                        onClick = if (isAdmin) onOpenAdmin else onOpenPublish,
                                        modifier = Modifier.testTag("empty_open_publish_button")
                                    ) {
                                        Text(if (isAdmin) "Open Admin Console" else "Publish First App")
                                    }
                                }
                            } else null
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { app ->
                        StoreAppCard(
                            app = app,
                            installed = installedMap[app.packageName],
                            isOwner = currentUid.isNotBlank() && app.ownerUid == currentUid,
                            onClick = { onSelectApp(app) },
                            onActionClick = { onInstallClick(app) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreAppCard(
    app: ManagedApp,
    installed: InstalledPackageState?,
    isOwner: Boolean,
    onClick: () -> Unit,
    onActionClick: () -> Unit
) {
    val updateAvailable = installed != null && app.latestVersionCode > installed.versionCode
    val isUpToDate = installed != null && app.latestVersionCode <= installed.versionCode
    val channelColor = when (ReleaseChannel.fromRaw(app.channel)) {
        ReleaseChannel.STABLE -> MaterialTheme.colorScheme.primary
        ReleaseChannel.BETA -> MaterialTheme.colorScheme.secondary
        ReleaseChannel.INTERNAL -> MaterialTheme.colorScheme.tertiary
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("app_card_${app.packageName}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppMonogramAvatar(
                    appName = app.name,
                    accentHex = app.accentHex,
                    size = 52.dp,
                    iconUrl = app.iconUrl
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = app.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (app.visibility == "ADMIN_ONLY") {
                            Spacer(modifier = Modifier.width(6.dp))
                            StatusPill(
                                text = "Draft",
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        } else if (isOwner) {
                            Spacer(modifier = Modifier.width(6.dp))
                            StatusPill(
                                text = "Yours",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (app.publisherName.isNotBlank()) {
                            "${app.publisherName} • ${app.packageName}"
                        } else {
                            app.packageName
                        },
                        style = MonoBadgeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = app.channel,
                            containerColor = channelColor.copy(alpha = 0.16f),
                            contentColor = channelColor
                        )
                        Text(
                            text = "v${app.latestVersionName} (${app.latestVersionCode})",
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (app.sha256.isNotBlank()) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = "SHA-256 verified",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            if (app.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = app.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatBytes(app.sizeBytes),
                        style = MonoBadgeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDownward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "${app.downloadCount}",
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (updateAvailable && installed != null) {
                        Text(
                            text = "From v${installed.versionName}",
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }

                when {
                    isUpToDate -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Up to date",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Installed",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    app.apkUrl.isBlank() -> {
                        OutlinedButton(
                            onClick = onClick,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text("Details")
                        }
                    }

                    else -> {
                        Button(
                            onClick = onActionClick,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (updateAvailable) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                contentColor = if (updateAvailable) {
                                    MaterialTheme.colorScheme.onTertiary
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                }
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (updateAvailable) "Update" else "Install")
                        }
                    }
                }
            }
        }
    }
}
