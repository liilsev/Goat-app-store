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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.InstalledPackageState
import com.example.model.ManagedApp
import com.example.model.AppCategory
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
    onOpenPublish: () -> Unit = {},
    onOpenApp: (ManagedApp) -> Unit = {},
    progress: Map<String, Int> = emptyMap()
) {
    var searchQuery by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("ALL") }
    val apps = (appsState as? UiState.Success)?.data.orEmpty()
    val updates = apps.filter { app ->
        val installed = installedMap[app.packageName]
        installed != null && app.latestVersionCode > installed.versionCode && app.apkUrl.isNotBlank()
    }

    // Two cards side by side on a phone, more on wider screens.
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Goat Store",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        if (apps.size == 1) "1 app" else "${apps.size} apps",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRefresh, modifier = Modifier.testTag("store_refresh_button")) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = MaterialTheme.colorScheme.onBackground)
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth().testTag("store_search_input"),
                placeholder = { Text("Search apps") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White.copy(alpha = 0.10f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
                )
            )
        }

        if (updates.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                GlassCard(Modifier.fillMaxWidth(), backgroundColor = MaterialTheme.colorScheme.tertiaryContainer) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (updates.size == 1) "1 update ready" else "${updates.size} updates ready",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Button(onClick = { updates.forEach(onInstallClick) }) { Text("Update all") }
                    }
                }
            }
        }

        val categories = AppCategory.entries.filter { entry -> apps.any { it.category == entry.name } }
        if (categories.size > 1) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("ALL" to "All") + categories.map { it.name to it.label }) { (key, label) ->
                        FilterChip(
                            selected = category == key,
                            onClick = { category = key },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }
            }
        }

        when (appsState) {
            UiState.Loading -> item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyArtworkCard(
                    title = "Catalog unavailable",
                    message = appsState.message,
                    action = { OutlinedButton(onClick = onRefresh) { Text("Retry") } }
                )
            }

            is UiState.Success -> {
                val query = searchQuery.trim()
                val shown = apps.filter { app ->
                    (category == "ALL" || app.category == category) &&
                        (query.isEmpty() || app.name.contains(query, true) ||
                            app.packageName.contains(query, true) || app.description.contains(query, true))
                }
                if (shown.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyArtworkCard(
                            title = if (apps.isEmpty()) "No apps yet" else "Nothing found",
                            message = if (apps.isEmpty()) "Published apps show up here." else "Try another search or category.",
                            action = if (apps.isEmpty() && isAdmin) {
                                { Button(onClick = onOpenAdmin) { Text("Open admin") } }
                            } else {
                                null
                            }
                        )
                    }
                } else {
                    items(shown, key = { it.id }) { app ->
                        StoreAppCard(
                            app = app,
                            installed = installedMap[app.packageName],
                            isOwner = currentUid.isNotBlank() && app.ownerUid == currentUid,
                            progress = progress[app.id],
                            onClick = { onSelectApp(app) },
                            onInstall = { onInstallClick(app) },
                            onOpen = { onOpenApp(app) }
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
    progress: Int?,
    onClick: () -> Unit,
    onInstall: () -> Unit,
    onOpen: () -> Unit
) {
    val update = installed != null && app.latestVersionCode > installed.versionCode
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("app_card_${app.packageName}")
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AppMonogramAvatar(appName = app.name, accentHex = app.accentHex, size = 112.dp, iconUrl = app.iconUrl)
            Spacer(Modifier.height(10.dp))
            Text(
                app.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val tag = when {
                app.visibility == "ADMIN_ONLY" -> "draft"
                app.channel != "STABLE" -> ReleaseChannel.fromRaw(app.channel).label
                isOwner -> "yours"
                else -> null
            }
            val details = listOfNotNull(
                "v${app.latestVersionName}",
                formatBytes(app.sizeBytes).takeIf { app.sizeBytes > 0 },
                tag
            )
            Text(
                details.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            // Always two lines tall, so cards in a row line up.
            Text(
                app.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            val wide = Modifier.fillMaxWidth()
            when {
                progress != null -> Button(onClick = {}, enabled = false, modifier = wide) {
                    Text(if (progress < 0) "Installing" else "$progress%")
                }
                installed != null && !update -> OutlinedButton(onClick = onOpen, modifier = wide) { Text("Open") }
                app.apkUrl.isBlank() -> OutlinedButton(onClick = onClick, modifier = wide) { Text("View") }
                else -> Button(onClick = onInstall, modifier = wide) { Text(if (update) "Update" else "Install") }
            }
        }
    }
}
