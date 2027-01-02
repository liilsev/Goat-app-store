package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.ObsidianBg
import com.example.data.LinkedAccount
import com.example.data.LinkState
import com.example.auth.readGoatProfile
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.shadow
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.ui.screens.PublisherRequests
import com.example.ui.screens.AccessCards
import androidx.compose.material3.TextButton
import com.google.firebase.auth.auth
import com.google.firebase.Firebase
import com.example.ui.screens.AccountCard
import com.example.data.AccountLink
import com.example.auth.resendVerification
import com.example.auth.goatNumber
import com.example.auth.signOutUser
import com.example.model.MainTab
import com.example.model.ManagedApp
import com.example.model.UiState
import com.example.ui.components.ClearGlassBackdrop
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AppDetailSheet
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.PublisherStudioScreen
import com.example.ui.components.TaskBanner
import com.example.ui.screens.StoreScreen
import com.example.ui.screens.SubmitCrashDialog
import com.example.ui.theme.GlassNavSurface
import com.example.ui.theme.GlassRimBright
import com.example.ui.theme.GlassRimSoft
import com.example.viewmodel.GoatStoreViewModel
import kotlinx.coroutines.launch

@Composable
private fun SessionAccountCard(storeName: String) {
    val context = LocalContext.current
    val user = Firebase.auth.currentUser ?: return
    var message by remember { mutableStateOf("") }
    val installed = remember { AccountLink.isInstalled(context) }
    // Picture and details from the Goat Account app when it holds this same account,
    // otherwise from the profile document. Read again after editing it over there.
    var refresh by remember { mutableStateOf(0) }
    LifecycleResumeEffect(user.uid) {
        refresh++
        onPauseOrDispose {}
    }
    val info by produceState<LinkedAccount?>(null, user.uid, refresh) {
        val linked = AccountLink.read(context)
            .takeIf { it.state == LinkState.READY && it.email.equals(user.email, ignoreCase = true) }
        value = linked ?: readGoatProfile(context)
    }
    AccountCard(
        name = info?.name?.ifBlank { null } ?: user.displayName?.ifBlank { null } ?: storeName,
        handle = info?.handle.orEmpty(),
        number = info?.number?.takeIf { it > 0 } ?: goatNumber(user.uid),
        email = user.email.orEmpty(),
        avatar = info?.avatar,
        bio = info?.bio.orEmpty(),
        phone = info?.phone.orEmpty(),
        createdAt = info?.createdAt?.takeIf { it > 0 } ?: user.metadata?.creationTimestamp ?: 0L,
        avatarUrl = user.photoUrl?.toString()
    ) {
        if (installed) {
            TextButton(onClick = { runCatching { context.startActivity(AccountLink.manageIntent()) } }) {
                Text("Manage in Goat Account")
            }
        }
        if (!user.isEmailVerified) {
            TextButton(onClick = { resendVerification { message = it } }) { Text("Resend verification email") }
        }
        if (message.isNotBlank()) Text(message)
    }
}

private data class TabItem(
    val tab: MainTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val mainTabs = listOf(
    TabItem(MainTab.STORE, R.string.tab_store, Icons.Rounded.Storefront, Icons.Outlined.Storefront),
    TabItem(MainTab.DOWNLOADS, R.string.tab_downloads, Icons.Rounded.Download, Icons.Outlined.Download),
    TabItem(MainTab.PUBLISH, R.string.tab_publish, Icons.Rounded.CloudUpload, Icons.Outlined.CloudUpload),
    TabItem(MainTab.DASHBOARD, R.string.tab_dashboard, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    TabItem(MainTab.ANALYTICS, R.string.tab_analytics, Icons.Rounded.Analytics, Icons.Outlined.Analytics),
    TabItem(MainTab.ADMIN, R.string.tab_admin, Icons.Rounded.AdminPanelSettings, Icons.Outlined.AdminPanelSettings)
)

@Composable
fun GoatStoreShell(
    viewModel: GoatStoreViewModel,
    initialTabRoute: String? = null,
    /** A packageName from a goatstore://app/<packageName> link, opening straight to that app. */
    initialAppPackage: String? = null,
    /** Set when browsing with the Goat Account app's account and no session of our own. */
    guestAccount: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val appsState by viewModel.appsState.collectAsStateWithLifecycle()
    val myPublishedAppsState by viewModel.myPublishedAppsState.collectAsStateWithLifecycle()
    val downloadsState by viewModel.downloadsState.collectAsStateWithLifecycle()
    val crashesState by viewModel.crashesState.collectAsStateWithLifecycle()
    val analyticsState by viewModel.analyticsState.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
    val adminGrants by viewModel.adminGrants.collectAsStateWithLifecycle()
    val installedMap by viewModel.installedMap.collectAsStateWithLifecycle()
    val permissionHealth by viewModel.permissionHealth.collectAsStateWithLifecycle()
    val vaultState by viewModel.vaultState.collectAsStateWithLifecycle()
    val releasesState by viewModel.selectedAppReleases.collectAsStateWithLifecycle()
    val publisherStatus by viewModel.publisherStatus.collectAsStateWithLifecycle()
    val publishers by viewModel.publishers.collectAsStateWithLifecycle()
    val canPublish = publisherStatus == "APPROVED"

    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshInstalledStates()
        viewModel.refreshPermissionHealth()
        onPauseOrDispose {}
    }

    val currentUid = remember(profile?.userId, vaultState.isAdminUser) {
        viewModel.currentUserId().ifBlank { profile?.userId.orEmpty() }
    }
    val myPublishedCount = remember(myPublishedAppsState) {
        (myPublishedAppsState as? UiState.Success)?.data?.size ?: 0
    }
    val myPendingCount = remember(myPublishedAppsState) {
        (myPublishedAppsState as? UiState.Success)?.data?.count { it.visibility == "PENDING_REVIEW" } ?: 0
    }

    val visibleTabs = remember(vaultState.isAdminUser, canPublish) {
        if (guestAccount != null) {
            mainTabs.filter { it.tab == MainTab.STORE || it.tab == MainTab.DASHBOARD }
                .map { if (it.tab == MainTab.DASHBOARD) it.copy(labelRes = R.string.tab_account) else it }
        } else if (vaultState.isAdminUser) {
            mainTabs.filter { it.tab != MainTab.PUBLISH }
        } else {
            mainTabs.filter {
                it.tab == MainTab.STORE ||
                    it.tab == MainTab.DOWNLOADS ||
                    (it.tab == MainTab.PUBLISH && canPublish) ||
                    it.tab == MainTab.DASHBOARD
            }
        }
    }

    var currentTab by remember(initialTabRoute) {
        val requested = MainTab.entries.firstOrNull { it.route.equals(initialTabRoute, true) } ?: MainTab.STORE
        mutableStateOf(requested)
    }
    var detailApp by remember { mutableStateOf<ManagedApp?>(null) }
    var crashDialogApp by remember { mutableStateOf<ManagedApp?>(null) }

    // Re-armed only when a fresh deep link arrives; cleared once matched so a
    // later catalog refresh doesn't keep reopening a sheet the person dismissed.
    var pendingDeepLinkPackage by remember(initialAppPackage) { mutableStateOf(initialAppPackage) }
    LaunchedEffect(pendingDeepLinkPackage, appsState) {
        val pkg = pendingDeepLinkPackage ?: return@LaunchedEffect
        val apps = (appsState as? UiState.Success)?.data ?: return@LaunchedEffect
        val match = apps.firstOrNull { it.packageName == pkg } ?: return@LaunchedEffect
        currentTab = MainTab.STORE
        detailApp = match
        pendingDeepLinkPackage = null
    }

    LaunchedEffect(vaultState.isAdminUser, currentTab) {
        if (!vaultState.isAdminUser && (currentTab == MainTab.ANALYTICS || currentTab == MainTab.ADMIN)) {
            currentTab = MainTab.STORE
        }
    }

    LaunchedEffect(canPublish, currentTab) {
        if (!canPublish && currentTab == MainTab.PUBLISH) currentTab = MainTab.DASHBOARD
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Banned people get this instead of the store. The admin can't ban themselves.
    if (profile?.accountStatus == "SUSPENDED" && !vaultState.isAdminUser) {
        ClearGlassBackdrop {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Your account is banned", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                TextButton(
                    onClick = {
                        signOutUser(
                            credentialManager = credentialManager,
                            scope = scope,
                            onBeforeSignOut = { viewModel.cancelAllListeners() }
                        )
                    }
                ) { Text("Sign out") }
            }
        }
        return
    }

    ClearGlassBackdrop {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp
            // The bar gets out of the way while the keyboard is open.
            val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    // Sits below the page, so it never covers what you are reading or typing.
                    Column {
                        TaskBanner(tasks.values, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                        if (!useRail && !typing) {
                            GlassFloatingNavBar(
                                tabs = visibleTabs,
                                currentTab = currentTab,
                                onSelectTab = { currentTab = it },
                                modifier = Modifier
                                    .navigationBarsPadding()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                },
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = GlassNavSurface,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .border(
                                        width = 1.dp,
                                        color = GlassRimSoft,
                                        shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)
                                    )
                            ) {
                                visibleTabs.forEach { item ->
                                    val selected = currentTab == item.tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTab = item.tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = stringResource(item.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(item.labelRes)) },
                                        modifier = Modifier.testTag("rail_${item.tab.route}")
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 840.dp)
                                    .fillMaxSize()
                            ) {
                                when (currentTab) {
                                    MainTab.STORE -> StoreScreen(
                                        appsState = appsState,
                                        installedMap = installedMap,
                                        isAdmin = vaultState.isAdminUser,
                                        currentUid = currentUid,
                                        onRefresh = { viewModel.refreshInstalledStates() },
                                        onSelectApp = { app ->
                                            detailApp = app
                                            viewModel.observeReleasesFor(app.id, isOwner = currentUid.isNotBlank() && app.ownerUid == currentUid)
                                        },
                                        onInstallClick = { viewModel.startDownloadAndInstall(it) },
                                        onOpenApp = { viewModel.openApp(it) },
                                        progress = progress,
                                        onOpenAdmin = { currentTab = MainTab.ADMIN },
                                        onOpenPublish = {
                                            currentTab = if (guestAccount != null) MainTab.DASHBOARD else MainTab.PUBLISH
                                        }
                                    )

                                    MainTab.DOWNLOADS -> DownloadsScreen(
                                        appsState = appsState,
                                        downloadsState = downloadsState,
                                        installedMap = installedMap,
                                        onRetryOrUpdateApp = { viewModel.startDownloadAndInstall(it) },
                                        onCancelOrDelete = { viewModel.cancelOrDeleteDownload(it) },
                                        onOpenStore = { currentTab = MainTab.STORE }
                                    )

                                    MainTab.PUBLISH -> PublisherStudioScreen(
                                        appsState = myPublishedAppsState,
                                        currentUid = currentUid,
                                        isAdmin = vaultState.isAdminUser,
                                        profile = profile,
                                        onInspectApk = { viewModel.inspectLocalApk(it) },
                                        onPublish = { id, nm, pkg, cat, ch, vis, desc, vn, vc, sdk, sz, notes, url, sha, hex, force, pubName, icUrl ->
                                            viewModel.publishAppOrRelease(
                                                existingAppId = id,
                                                name = nm,
                                                packageName = pkg,
                                                category = cat,
                                                channel = ch,
                                                visibility = vis,
                                                description = desc,
                                                versionName = vn,
                                                versionCode = vc,
                                                minSdk = sdk,
                                                sizeBytes = sz,
                                                releaseNotes = notes,
                                                apkUrl = url,
                                                sha256 = sha,
                                                accentHex = hex,
                                                forceUpdate = force,
                                                publisherNameOverride = pubName,
                                                iconUrl = icUrl
                                            )
                                        },
                                        onSelectApp = { app ->
                                            detailApp = app
                                            viewModel.observeReleasesFor(app.id, isOwner = true)
                                        },
                                        onDeleteApp = { app -> viewModel.deleteApp(app.id, app.name) },
                                        onMessage = { msg -> snackbarHostState.tryShow(scope, msg) }
                                    )

                                    MainTab.DASHBOARD -> if (guestAccount != null) {
                                        Box(Modifier.padding(16.dp)) { guestAccount() }
                                    } else DashboardScreen(
                                        canPublish = canPublish,
                                        accountCard = {
                                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                                SessionAccountCard(profile?.displayName.orEmpty())
                                                AccessCards(
                                                    publisherStatus = publisherStatus,
                                                    isAdmin = vaultState.isAdminUser,
                                                    onRequestPublisher = { viewModel.requestPublisher() },
                                                    onUnlockAdmin = { viewModel.unlockAdmin(it) },
                                                    onOpenAdmin = { currentTab = MainTab.ADMIN }
                                                )
                                            }
                                        },
                                        appsState = appsState,
                                        downloadsState = downloadsState,
                                        installedMap = installedMap,
                                        profile = profile,
                                        permissionHealth = permissionHealth,
                                        deviceOwnerCommand = viewModel.deviceOwnerCommand(),
                                        onRefreshPermissions = { viewModel.refreshPermissionHealth() },
                                        onOpenUnknownSources = { viewModel.openUnknownSourcesSettings() },
                                        onUpdatePreference = { a, b, c, d, e, f, g ->
                                            viewModel.updatePreferences(a, b, c, d, e, f, g)
                                        },
                                        onSendTestNotification = { viewModel.sendTestReleaseNotification() },
                                        onCancelOrDeleteDownload = { viewModel.cancelOrDeleteDownload(it) },
                                        myPublishedCount = myPublishedCount,
                                        myPendingCount = myPendingCount,
                                        onOpenPublish = { currentTab = MainTab.PUBLISH },
                                        onSignOut = {
                                            signOutUser(
                                                credentialManager = credentialManager,
                                                scope = scope,
                                                onBeforeSignOut = { viewModel.cancelAllListeners() }
                                            )
                                        },
                                        onMessage = { msg ->
                                            snackbarHostState.tryShow(scope, msg)
                                        }
                                    )

                                    MainTab.ANALYTICS -> if (vaultState.isAdminUser) {
                                        AnalyticsScreen(
                                            appsState = appsState,
                                            crashesState = crashesState,
                                            analyticsState = analyticsState,
                                            onSubmitCrash = { app, sev, title, trace ->
                                                viewModel.submitCrash(app, sev, title, trace)
                                            }
                                        )
                                    } else {
                                        StoreScreen(
                                            appsState = appsState,
                                            installedMap = installedMap,
                                            isAdmin = false,
                                            currentUid = currentUid,
                                            onRefresh = { viewModel.refreshInstalledStates() },
                                            onSelectApp = { app ->
                                                detailApp = app
                                                viewModel.observeReleasesFor(app.id)
                                            },
                                            onInstallClick = { viewModel.startDownloadAndInstall(it) },
                                        onOpenApp = { viewModel.openApp(it) },
                                        progress = progress,
                                            onOpenAdmin = {},
                                            onOpenPublish = { currentTab = MainTab.PUBLISH }
                                        )
                                    }

                                    MainTab.ADMIN -> if (vaultState.isAdminUser) {
                                        AdminScreen(
                                            vaultState = vaultState,
                                            appsState = appsState,
                                            users = allUsers,
                                            adminGrants = adminGrants,
                                            crashesState = crashesState,
                                            analyticsState = analyticsState,
                                            deviceOwnerCommand = viewModel.deviceOwnerCommand(),
                                            onSetupOrRotateVault = { p, c -> viewModel.setupOrRotateVaultPasscode(p, c) },
                                            onUnlockVault = { viewModel.unlockVault(it) },
                                            onLockVault = { viewModel.lockVault() },
                                            onInspectApk = { viewModel.inspectLocalApk(it) },
                                            onPublish = { id, nm, pkg, cat, ch, vis, desc, vn, vc, sdk, sz, notes, url, sha, hex, force, pubName, icUrl ->
                                                viewModel.publishAppOrRelease(
                                                    existingAppId = id,
                                                    name = nm,
                                                    packageName = pkg,
                                                    category = cat,
                                                    channel = ch,
                                                    visibility = vis,
                                                    description = desc,
                                                    versionName = vn,
                                                    versionCode = vc,
                                                    minSdk = sdk,
                                                    sizeBytes = sz,
                                                    releaseNotes = notes,
                                                    apkUrl = url,
                                                    sha256 = sha,
                                                    accentHex = hex,
                                                    forceUpdate = force,
                                                    publisherNameOverride = pubName,
                                                    iconUrl = icUrl
                                                )
                                            },
                                            onSetUserSuspended = { uid, susp -> viewModel.setUserSuspended(uid, susp) },
                                            onSetUserAdminRole = { uid, email, grant -> viewModel.setUserAdminRole(uid, email, grant) },
                                            onUpdateCrashStatus = { id, st -> viewModel.updateCrashStatus(id, st) },
                                            onDeleteCrashReport = { viewModel.deleteCrashReport(it) },
                                            onApproveApp = { viewModel.approveApp(it) },
                                            onRejectApp = { app, reason -> viewModel.rejectApp(app, reason) },
                                            myUid = currentUid,
                                            onRemoveUser = { viewModel.removeUser(it) },
                                            publisherRequests = {
                                                PublisherRequests(publishers) { uid, ok -> viewModel.setPublisher(uid, ok) }
                                            },
                                            onMessage = { msg ->
                                                snackbarHostState.tryShow(scope, msg)
                                            }
                                        )
                                    } else {
                                        StoreScreen(
                                            appsState = appsState,
                                            installedMap = installedMap,
                                            isAdmin = false,
                                            currentUid = currentUid,
                                            onRefresh = { viewModel.refreshInstalledStates() },
                                            onSelectApp = { app ->
                                                detailApp = app
                                                viewModel.observeReleasesFor(app.id)
                                            },
                                            onInstallClick = { viewModel.startDownloadAndInstall(it) },
                                        onOpenApp = { viewModel.openApp(it) },
                                        progress = progress,
                                            onOpenAdmin = {},
                                            onOpenPublish = { currentTab = MainTab.PUBLISH }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val activeDetail = detailApp
    if (activeDetail != null) {
        AppDetailSheet(
            app = activeDetail,
            installed = installedMap[activeDetail.packageName],
            releasesState = releasesState,
            isAdmin = vaultState.isAdminUser,
            canManage = vaultState.isAdminUser ||
                (canPublish && currentUid.isNotBlank() && activeDetail.ownerUid == currentUid &&
                    activeDetail.visibility != "BANNED"),
            onSetBanned = { banned ->
                viewModel.setAppBanned(activeDetail, banned)
                detailApp = null
            },
            onDismiss = {
                detailApp = null
                viewModel.clearSelectedReleases()
            },
            onInstallRemote = { viewModel.startDownloadAndInstall(activeDetail) },
            onOpen = { viewModel.openApp(activeDetail) },
            progress = progress[activeDetail.id],
            canReport = guestAccount == null,
            onInstallLocalUri = { uri ->
                viewModel.installFromLocalUri(uri, activeDetail.sha256, activeDetail.name)
            },
            onRollback = { rel ->
                viewModel.rollbackRelease(activeDetail.id, rel)
            },
            onReportCrash = {
                crashDialogApp = activeDetail
                detailApp = null
            },
            onDeleteApp = {
                viewModel.deleteApp(activeDetail.id, activeDetail.name)
                detailApp = null
            },
            onApproveApp = {
                viewModel.approveApp(activeDetail)
                detailApp = null
            },
            onRejectApp = { reason ->
                viewModel.rejectApp(activeDetail, reason)
                detailApp = null
            }
        )
    }

    val activeCrashTarget = crashDialogApp
    if (activeCrashTarget != null) {
        val list = (appsState as? UiState.Success)?.data ?: emptyList()
        SubmitCrashDialog(
            apps = list,
            preselectedApp = activeCrashTarget,
            onDismiss = { crashDialogApp = null },
            onSubmit = { app, sev, title, trace ->
                viewModel.submitCrash(app, sev, title, trace)
                crashDialogApp = null
            }
        )
    }
}

@Composable
private fun GlassFloatingNavBar(
    tabs: List<TabItem>,
    currentTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(30.dp)
    val rimBrush = Brush.linearGradient(
        colors = listOf(GlassRimBright, GlassRimSoft, Color(0x402EE6A6)),
        start = Offset.Zero,
        end = Offset(900f, 160f)
    )
    val fillBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.14f),
            GlassNavSurface
        )
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .height(68.dp)
            .clip(shape)
            .background(ObsidianBg.copy(alpha = 0.94f), shape)
            .background(fillBrush, shape)
            .border(1.dp, rimBrush, shape)
            .padding(horizontal = if (tabs.size >= 5) 4.dp else 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEach { item ->
            val selected = currentTab == item.tab
            val pillColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    Color.Transparent
                },
                label = "navPill"
            )
            val contentColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                label = "navContent"
            )
            val label = stringResource(item.labelRes)
            val itemShape = RoundedCornerShape(22.dp)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(itemShape)
                    .background(pillColor, itemShape)
                    .then(
                        if (selected) {
                            Modifier.border(
                                0.75.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                itemShape
                            )
                        } else Modifier
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true),
                        onClick = { onSelectTab(item.tab) }
                    )
                    .padding(vertical = 6.dp)
                    .testTag("nav_${item.tab.route}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    style = (if (tabs.size >= 5) {
                        MaterialTheme.typography.labelSmall
                    } else {
                        MaterialTheme.typography.labelMedium
                    }).copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun SnackbarHostState.tryShow(
    scope: kotlinx.coroutines.CoroutineScope,
    message: String
) {
    scope.launch { showSnackbar(message) }
}
