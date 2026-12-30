package com.example.viewmodel

import android.content.Context
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.example.data.compressScreenshot
import com.example.data.StoreFiles
import androidx.compose.runtime.mutableStateListOf
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.GoatStoreApp
import com.example.background.GoatUpdateJobService
import com.example.data.GoatRepository
import com.example.data.Publisher
import com.example.installer.ApkInstallerManager
import com.example.installer.GoatDeviceAdminReceiver
import com.example.model.AdminGrant
import com.example.model.AdminVaultConfig
import com.example.model.AnalyticsEvent
import com.example.model.ApkInspectionResult
import com.example.model.AppRelease
import com.example.model.CrashReport
import com.example.model.CrashSeverity
import com.example.model.CrashStatus
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import com.example.model.InstalledPackageState
import com.example.model.ManagedApp
import com.example.model.PermissionHealth
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.notifications.UpdateNotifier
import com.example.ui.components.Task
import com.example.security.VaultCrypto
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminVaultState(
    val loading: Boolean = true,
    val isAdminUser: Boolean = false,
    val hasVaultPasscode: Boolean = false,
    val unlocked: Boolean = false,
    val failedAttempts: Int = 0,
    val lockedUntilMillis: Long = 0L,
    val errorMessage: String? = null
)

class GoatStoreViewModel(
    private val appContext: Context,
    private val repository: GoatRepository,
    private val installerManager: ApkInstallerManager
) : ViewModel() {

    private val _appsState = MutableStateFlow<UiState<List<ManagedApp>>>(UiState.Loading)
    val appsState: StateFlow<UiState<List<ManagedApp>>> = _appsState.asStateFlow()

    private val _myPublishedAppsState = MutableStateFlow<UiState<List<ManagedApp>>>(UiState.Loading)
    val myPublishedAppsState: StateFlow<UiState<List<ManagedApp>>> = _myPublishedAppsState.asStateFlow()

    private val _downloadsState = MutableStateFlow<UiState<List<DownloadRecord>>>(UiState.Loading)
    val downloadsState: StateFlow<UiState<List<DownloadRecord>>> = _downloadsState.asStateFlow()

    private val _crashesState = MutableStateFlow<UiState<List<CrashReport>>>(UiState.Loading)
    val crashesState: StateFlow<UiState<List<CrashReport>>> = _crashesState.asStateFlow()

    private val _analyticsState = MutableStateFlow<UiState<List<AnalyticsEvent>>>(UiState.Loading)
    val analyticsState: StateFlow<UiState<List<AnalyticsEvent>>> = _analyticsState.asStateFlow()

    private val _profile = MutableStateFlow<UserProfile?>(null)
    val profile: StateFlow<UserProfile?> = _profile.asStateFlow()

    private val _allUsers = MutableStateFlow<List<UserProfile>>(emptyList())
    val allUsers: StateFlow<List<UserProfile>> = _allUsers.asStateFlow()

    private val _adminGrants = MutableStateFlow<List<AdminGrant>>(emptyList())
    val adminGrants: StateFlow<List<AdminGrant>> = _adminGrants.asStateFlow()

    private val _installedMap = MutableStateFlow<Map<String, InstalledPackageState>>(emptyMap())
    val installedMap: StateFlow<Map<String, InstalledPackageState>> = _installedMap.asStateFlow()

    private val _selectedAppReleases = MutableStateFlow<UiState<List<AppRelease>>>(UiState.Loading)
    val selectedAppReleases: StateFlow<UiState<List<AppRelease>>> = _selectedAppReleases.asStateFlow()

    private val _permissionHealth = MutableStateFlow(GoatDeviceAdminReceiver.inspectPermissions(appContext))
    val permissionHealth: StateFlow<PermissionHealth> = _permissionHealth.asStateFlow()

    private val _vaultState = MutableStateFlow(AdminVaultState())
    val vaultState: StateFlow<AdminVaultState> = _vaultState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val activeDownloadJobs = mutableMapOf<String, Job>()
    private var releasesJob: Job? = null
    private var adminStreamsJob: Job? = null
    private var userStreamsJob: Job? = null
    private var cachedVaultConfig: AdminVaultConfig? = null
    private val notifiedVersionKeys = mutableSetOf<String>()
    private val isAdminFlag = MutableStateFlow(false)

    init {
        bootstrapSession()
    }

    /** Not signed in inside the store: browsing and installing only. */
    val isGuest: Boolean get() = repository.currentUserId().isBlank()

    private fun bootstrapSession() {
        if (isGuest) {
            _vaultState.value = AdminVaultState(loading = false)
            _myPublishedAppsState.value = UiState.Success(emptyList())
            _downloadsState.value = UiState.Success(emptyList())
            userStreamsJob = viewModelScope.launch { collectApps(isAdmin = false) }
            return
        }
        // Admin screens stay closed until the admin password is entered in this session.
        isAdminFlag.value = false
        _vaultState.value = AdminVaultState(loading = false)
        viewModelScope.launch {
            repository.ensureUserProfile(installedCount = _installedMap.value.size)
            repository.recordAnalyticsEvent(eventType = "SESSION_ACTIVE")
            flushPendingCrash()
            startCoreStreams(false)
        }
    }

    private val _publisherStatus = MutableStateFlow<String?>(null)
    val publisherStatus: StateFlow<String?> = _publisherStatus.asStateFlow()

    private val _publishers = MutableStateFlow<List<Publisher>>(emptyList())
    val publishers: StateFlow<List<Publisher>> = _publishers.asStateFlow()

    fun unlockAdmin(password: String) {
        if (isGuest || password.isBlank()) return
        viewModelScope.launch {
            repository.unlockAdmin(password)
                .onSuccess {
                    isAdminFlag.value = true
                    _vaultState.value = AdminVaultState(
                        loading = false,
                        isAdminUser = true,
                        hasVaultPasscode = true,
                        unlocked = true
                    )
                    startCoreStreams(true)
                    startAdminStreams()
                    _messages.tryEmit("Admin dashboard unlocked.")
                }
                .onFailure { err ->
                    val denied = (err as? FirebaseFirestoreException)?.code ==
                        FirebaseFirestoreException.Code.PERMISSION_DENIED
                    _messages.tryEmit(if (denied) "Wrong admin password." else err.localizedMessage ?: "Could not unlock.")
                }
        }
    }

    fun requestPublisher() {
        viewModelScope.launch {
            repository.requestPublisher()
                .onSuccess { _messages.tryEmit("Request sent. An admin has to approve it.") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Could not send the request.") }
        }
    }

    fun setPublisher(uid: String, approve: Boolean) {
        viewModelScope.launch {
            repository.setPublisher(uid, approve)
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Could not save.") }
        }
    }

    /** Signing out stops the streams; the same account signing back in reuses this view model. */
    fun resumeIfStopped() {
        if (userStreamsJob?.isCancelled == true) bootstrapSession()
    }

    private fun flushPendingCrash() {
        val pending = GoatStoreApp.consumePendingCrash(appContext) ?: return
        viewModelScope.launch {
            repository.submitCrashReport(
                appId = "goat-store",
                appName = "Goat Store",
                packageName = appContext.packageName,
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE.toLong(),
                severity = CrashSeverity.FATAL,
                title = pending.first,
                stackTrace = pending.second
            )
        }
    }

    private fun startCoreStreams(isAdmin: Boolean) {
        userStreamsJob?.cancel()
        userStreamsJob = viewModelScope.launch {
            launch {
                repository.observeMyProfile()
                    .catch { /* Keep last known profile on transient offline */ }
                    .collect { prof ->
                        _profile.value = prof
                        if (prof != null) {
                            if (prof.autoDownload) {
                                GoatUpdateJobService.schedule(
                                    appContext,
                                    prof.checkIntervalMinutes,
                                    prof.wifiOnly
                                )
                            } else {
                                GoatUpdateJobService.cancel(appContext)
                            }
                        }
                    }
            }
            launch { collectApps(isAdmin) }
            launch {
                repository.observeMyPublisherStatus()
                    .catch { /* Stays hidden until it can be read. */ }
                    .collect { _publisherStatus.value = it }
            }
            launch {
                repository.observeMyPublishedApps()
                    .map<List<ManagedApp>, UiState<List<ManagedApp>>> { UiState.Success(it) }
                    .catch { error -> emit(unwrapToError(error, "Unable to load your submissions.")) }
                    .collect { _myPublishedAppsState.value = it }
            }
            launch {
                repository.observeMyDownloads()
                    .map<List<DownloadRecord>, UiState<List<DownloadRecord>>> { UiState.Success(it) }
                    .catch { error -> emit(unwrapToError(error, "Unable to load download queue.")) }
                    .collect { _downloadsState.value = it }
            }
            if (isAdmin) {
                launch {
                    repository.observeCrashReports(isAdmin = true)
                        .map<List<CrashReport>, UiState<List<CrashReport>>> { UiState.Success(it) }
                        .catch { error -> emit(unwrapToError(error, "Unable to load crash reports.")) }
                        .collect { _crashesState.value = it }
                }
                launch {
                    repository.observeAnalyticsEvents(isAdmin = true)
                        .map<List<AnalyticsEvent>, UiState<List<AnalyticsEvent>>> { UiState.Success(it) }
                        .catch { error -> emit(unwrapToError(error, "Unable to load analytics.")) }
                        .collect { _analyticsState.value = it }
                }
            } else {
                _crashesState.value = UiState.Success(emptyList())
                _analyticsState.value = UiState.Success(emptyList())
            }
        }
    }

    private suspend fun collectApps(isAdmin: Boolean) {
        repository.observeApps(includeAdminOnly = isAdmin)
            .map<List<ManagedApp>, UiState<List<ManagedApp>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapToError(error, "Unable to load store catalog.")) }
            .collect { state ->
                _appsState.value = state
                if (state is UiState.Success) {
                    refreshInstalledStates(state.data)
                    checkForNewUpdateAlerts(state.data)
                }
            }
    }

    private fun startAdminStreams() {
        adminStreamsJob?.cancel()
        adminStreamsJob = viewModelScope.launch {
            launch {
                repository.observePublishers()
                    .catch { error -> _messages.tryEmit(unwrapToError(error, "Unable to load publishers.").message) }
                    .collect { _publishers.value = it }
            }
            launch {
                repository.observeAllUsers()
                    .catch { error ->
                        val msg = unwrapToError(error, "Unable to load users.").message
                        _messages.tryEmit(msg)
                    }
                    .collect { _allUsers.value = it }
            }
            launch {
                repository.observeAdminGrants()
                    .catch { /* Handled gracefully */ }
                    .collect { _adminGrants.value = it }
            }
        }
    }

    private fun checkForNewUpdateAlerts(apps: List<ManagedApp>) {
        val prof = _profile.value ?: return
        if (!prof.notifyReleases) return
        val map = _installedMap.value
        apps.forEach { app ->
            val installed = map[app.packageName]
            if (installed != null && app.latestVersionCode > installed.versionCode) {
                val key = "${app.id}:${app.latestVersionCode}"
                if (notifiedVersionKeys.add(key)) {
                    UpdateNotifier.notifyNewUpdate(
                        context = appContext,
                        appId = app.id,
                        appName = app.name,
                        versionName = app.latestVersionName,
                        releaseNotes = app.releaseNotes
                    )
                }
            }
        }
    }

    /** appId to download percent; -1 while the system installer is working. */
    private val _progress = MutableStateFlow<Map<String, Int>>(emptyMap())
    val progress: StateFlow<Map<String, Int>> = _progress.asStateFlow()

    fun openApp(app: ManagedApp) {
        if (!installerManager.openApp(app.packageName)) _messages.tryEmit("${app.name} has no screen to open.")
    }

    fun refreshPermissionHealth() {
        _permissionHealth.value = GoatDeviceAdminReceiver.inspectPermissions(appContext)
    }

    fun refreshInstalledStates(apps: List<ManagedApp>? = null) {
        val list = apps ?: (_appsState.value as? UiState.Success)?.data ?: return
        val result = mutableMapOf<String, InstalledPackageState>()
        list.forEach { app ->
            installerManager.getInstalledState(app.packageName)?.let {
                result[app.packageName] = it
            }
        }
        _installedMap.value = result
    }

    fun openUnknownSourcesSettings() {
        installerManager.openUnknownSourcesSettings()
    }

    fun deviceOwnerCommand(): String = GoatDeviceAdminReceiver.provisionCommand(appContext)

    fun observeReleasesFor(appId: String, isOwner: Boolean = false) {
        releasesJob?.cancel()
        _selectedAppReleases.value = UiState.Loading
        releasesJob = viewModelScope.launch {
            repository.observeReleases(appId, includeAdminOnly = isAdminFlag.value, isOwner = isOwner)
                .map<List<AppRelease>, UiState<List<AppRelease>>> { UiState.Success(it) }
                .catch { error -> emit(unwrapToError(error, "Unable to load version history.")) }
                .collect { _selectedAppReleases.value = it }
        }
    }

    fun clearSelectedReleases() {
        releasesJob?.cancel()
        _selectedAppReleases.value = UiState.Loading
    }

    /** Uploads, downloads and installs in progress, shown at the bottom of the store. */
    private val _tasks = MutableStateFlow<Map<String, Task>>(emptyMap())
    val tasks: StateFlow<Map<String, Task>> = _tasks.asStateFlow()

    private fun showTask(key: String, task: Task) {
        if (_tasks.value[key] == task) return
        _tasks.update { it + (key to task) }
        UpdateNotifier.showProgress(appContext, key, task.title, task.step, task.percent, task.upload)
    }

    /** Ends a task. With a result, a normal notification says how it went. */
    private fun endTask(key: String, result: String? = null, detail: String = "") {
        _tasks.update { it - key }
        UpdateNotifier.clearProgress(appContext, key)
        if (result != null) UpdateNotifier.notifyInstallResult(appContext, result, detail, key.hashCode())
    }

    fun startDownloadAndInstall(app: ManagedApp) {
        if (app.apkUrl.isBlank()) {
            _messages.tryEmit("${app.name} has no HTTPS APK URL attached yet. Upload one in Admin or install a local APK.")
            return
        }
        if (!installerManager.canRequestInstalls()) {
            _messages.tryEmit("Allow installs from Goat Store, then tap install again.")
            openUnknownSourcesSettings()
            return
        }
        if (activeDownloadJobs.containsKey(app.id)) {
            _messages.tryEmit("${app.name} is already downloading.")
            return
        }
        showTask(app.id, Task(app.name, "Starting…", -1))
        val job = viewModelScope.launch {
            var installing = false
            var dlId = ""
            if (isGuest) {
                _messages.tryEmit("Downloading ${app.name}…")
            } else {
                dlId = repository.createDownloadRecord(app, DownloadStatus.DOWNLOADING).getOrElse {
                    _messages.tryEmit("Could not start download: ${it.localizedMessage ?: "error"}")
                    activeDownloadJobs.remove(app.id)
                    return@launch
                }
                repository.recordAnalyticsEvent("DOWNLOAD_STARTED", app.id, app.channel)
                repository.incrementAppDownloadCount(app.id)
            }

            var lastReportedPct = -10
            val res = installerManager.downloadAndInstallApk(
                apkUrl = app.apkUrl,
                expectedSha256 = app.sha256,
                appLabel = app.name,
                packageName = app.packageName,
                onProgress = { pct, downloaded, total ->
                    // Some servers don't say how big the file is; use the size on record.
                    val shown = if (total > 0L) pct
                    else if (app.sizeBytes > 0L) (downloaded * 100 / app.sizeBytes).toInt().coerceIn(0, 99)
                    else -1
                    showTask(app.id, Task(app.name, "Downloading", shown))
                    _progress.update { it + (app.id to shown.coerceAtLeast(0)) }
                    if (pct - lastReportedPct >= 10 || pct == 100) {
                        lastReportedPct = pct
                        launch {
                            repository.updateDownloadRecord(
                                dlId,
                                DownloadStatus.DOWNLOADING,
                                pct,
                                downloaded,
                                total
                            )
                        }
                    }
                },
                onVerifying = {
                    showTask(app.id, Task(app.name, "Checking…", -1))
                    launch {
                        repository.updateDownloadRecord(dlId, DownloadStatus.VERIFYING, 100, app.sizeBytes, app.sizeBytes)
                    }
                },
                onInstalling = {
                    installing = true
                    showTask(app.id, Task(app.name, "Installing…", -1))
                    _progress.update { it + (app.id to -1) }
                    launch {
                        repository.updateDownloadRecord(dlId, DownloadStatus.INSTALLING, 100, app.sizeBytes, app.sizeBytes)
                    }
                }
            )

            res.onSuccess {
                repository.updateDownloadRecord(dlId, DownloadStatus.INSTALLED, 100, app.sizeBytes, app.sizeBytes)
                repository.recordAnalyticsEvent("INSTALL_SUCCEEDED", app.id, app.channel)
                endTask(app.id)
                _messages.tryEmit("${app.name} installed.")
                refreshInstalledStates()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Install failed"
                repository.updateDownloadRecord(dlId, DownloadStatus.FAILED, 0, 0L, app.sizeBytes, msg)
                repository.recordAnalyticsEvent("INSTALL_FAILED", app.id, app.channel)
                repository.submitCrashReport(
                    appId = app.id,
                    appName = app.name,
                    packageName = app.packageName,
                    versionName = app.latestVersionName,
                    versionCode = app.latestVersionCode,
                    severity = CrashSeverity.ERROR,
                    title = "Install failure: ${err.javaClass.simpleName}",
                    stackTrace = err.stackTraceToString().take(4000)
                )
                _messages.tryEmit("Failed: $msg")
                // Failures while installing are already reported by the install receiver.
                endTask(app.id, "${app.name} failed".takeIf { !installing }, msg)
            }
            activeDownloadJobs.remove(app.id)
        }
        activeDownloadJobs[app.id] = job
        _progress.update { it + (app.id to 0) }
        job.invokeOnCompletion {
            _progress.update { it - app.id }
            endTask(app.id) // Cancelled; a finished one has already ended.
        }
    }

    fun installFromLocalUri(uri: Uri, expectedSha256: String, appName: String) {
        if (!installerManager.canRequestInstalls()) {
            _messages.tryEmit("Enable 'Install unknown apps' in Dashboard first.")
            return
        }
        viewModelScope.launch {
            val res = installerManager.installLocalApk(uri, expectedSha256, appName)
            res.onSuccess {
                _messages.tryEmit("Verified local APK and started PackageInstaller session.")
                refreshInstalledStates()
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "Local APK install failed.")
            }
        }
    }

    fun currentUserId(): String = repository.currentUserId()

    suspend fun inspectLocalApk(uri: Uri): Result<ApkInspectionResult> {
        return installerManager.inspectLocalApk(uri).onSuccess { apkDraft = it.packageName to uri }
    }

    /** The APK picked in the publish form: package name and file. It uploads on publish. */
    private var apkDraft: Pair<String, Uri>? = null

    fun cancelOrDeleteDownload(record: DownloadRecord) {
        activeDownloadJobs.remove(record.appId)?.cancel()
        viewModelScope.launch {
            if (record.status == DownloadStatus.DOWNLOADING.name || record.status == DownloadStatus.QUEUED.name) {
                repository.updateDownloadRecord(record.id, DownloadStatus.CANCELLED, record.progressPercent.toInt(), record.bytesDownloaded, record.totalBytes)
            } else {
                repository.deleteDownloadRecord(record.id)
            }
        }
    }

    fun updatePreferences(
        autoDownload: Boolean? = null,
        autoInstall: Boolean? = null,
        wifiOnly: Boolean? = null,
        notifyReleases: Boolean? = null,
        notifyInstalls: Boolean? = null,
        notifyCrashes: Boolean? = null,
        checkIntervalMinutes: Long? = null
    ) {
        viewModelScope.launch {
            val res = repository.updateMyPreferences(
                autoDownload = autoDownload,
                autoInstall = autoInstall,
                wifiOnly = wifiOnly,
                notifyReleases = notifyReleases,
                notifyInstalls = notifyInstalls,
                notifyCrashes = notifyCrashes,
                checkIntervalMinutes = checkIntervalMinutes
            )
            res.onFailure { _messages.tryEmit("Could not save preference.") }
        }
    }

    fun sendTestReleaseNotification() {
        UpdateNotifier.notifyNewUpdate(
            context = appContext,
            appId = "test-alert",
            appName = "Goat Store",
            versionName = BuildConfig.VERSION_NAME,
            releaseNotes = "Notifications are active for release updates and background installs."
        )
        _messages.tryEmit("Test alert sent.")
    }

    fun submitCrash(
        app: ManagedApp?,
        severity: CrashSeverity,
        title: String,
        stackTrace: String
    ) {
        viewModelScope.launch {
            val res = repository.submitCrashReport(
                appId = app?.id ?: "goat-store",
                appName = app?.name ?: "Goat Store",
                packageName = app?.packageName ?: appContext.packageName,
                versionName = app?.latestVersionName ?: BuildConfig.VERSION_NAME,
                versionCode = app?.latestVersionCode ?: BuildConfig.VERSION_CODE.toLong(),
                severity = severity,
                title = title,
                stackTrace = stackTrace
            )
            res.onSuccess {
                _messages.tryEmit("Crash report submitted to error log.")
                if (severity == CrashSeverity.FATAL && _profile.value?.notifyCrashes == true) {
                    UpdateNotifier.notifyCrashAlert(appContext, title, app?.name ?: "Goat Store")
                }
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "Failed to submit crash report.")
            }
        }
    }

    // --- Admin Vault ---

    fun loadVaultConfig() {
        if (!isAdminFlag.value) return
        viewModelScope.launch {
            _vaultState.value = _vaultState.value.copy(loading = true, errorMessage = null)
            repository.fetchAdminVaultConfig()
                .onSuccess { cfg ->
                    cachedVaultConfig = cfg
                    _vaultState.value = _vaultState.value.copy(
                        loading = false,
                        hasVaultPasscode = cfg != null,
                        errorMessage = null
                    )
                }
                .onFailure { err ->
                    _vaultState.value = _vaultState.value.copy(
                        loading = false,
                        errorMessage = err.localizedMessage ?: "Could not load vault configuration."
                    )
                }
        }
    }

    fun setupOrRotateVaultPasscode(passcode: String, confirm: String) {
        val current = _vaultState.value
        if (!current.isAdminUser) return
        if (passcode.length < 6) {
            _vaultState.value = current.copy(errorMessage = "Passcode must be at least 6 characters.")
            return
        }
        if (passcode != confirm) {
            _vaultState.value = current.copy(errorMessage = "Passcodes do not match.")
            return
        }
        viewModelScope.launch {
            _vaultState.value = current.copy(loading = true, errorMessage = null)
            val isExisting = cachedVaultConfig != null
            val res = repository.setOrRotateVaultPasscode(passcode.toCharArray(), isExisting)
            res.onSuccess { cfg ->
                cachedVaultConfig = cfg
                _vaultState.value = _vaultState.value.copy(
                    loading = false,
                    hasVaultPasscode = true,
                    unlocked = true,
                    failedAttempts = 0,
                    lockedUntilMillis = 0L,
                    errorMessage = null
                )
                startAdminStreams()
                _messages.tryEmit(if (isExisting) "Admin vault passcode rotated." else "Admin vault locked & unlocked.")
            }.onFailure { err ->
                _vaultState.value = _vaultState.value.copy(
                    loading = false,
                    errorMessage = err.localizedMessage ?: "Failed to save vault passcode."
                )
            }
        }
    }

    fun unlockVault(passcode: String) {
        val state = _vaultState.value
        val now = System.currentTimeMillis()
        if (now < state.lockedUntilMillis) {
            val secs = ((state.lockedUntilMillis - now) / 1000L).coerceAtLeast(1L)
            _vaultState.value = state.copy(errorMessage = "Too many attempts. Try again in ${secs}s.")
            return
        }
        val cfg = cachedVaultConfig ?: return
        val ok = VaultCrypto.verifyPasscode(
            passcode = passcode.toCharArray(),
            saltBase64 = cfg.saltBase64,
            expectedHashBase64 = cfg.hashBase64,
            iterations = cfg.iterations.toInt()
        )
        if (ok) {
            _vaultState.value = state.copy(
                unlocked = true,
                failedAttempts = 0,
                lockedUntilMillis = 0L,
                errorMessage = null
            )
            startAdminStreams()
        } else {
            val attempts = state.failedAttempts + 1
            val lockUntil = if (attempts >= 5) now + 30_000L else 0L
            _vaultState.value = state.copy(
                failedAttempts = attempts,
                lockedUntilMillis = lockUntil,
                errorMessage = if (lockUntil > 0L) {
                    "Locked for 30s after 5 failed attempts."
                } else {
                    "Incorrect vault passcode ($attempts/5)."
                }
            )
        }
    }

    fun lockVault() {
        adminStreamsJob?.cancel()
        isAdminFlag.value = false
        _vaultState.value = AdminVaultState(loading = false)
        startCoreStreams(false)
    }

    // --- Admin Actions ---

    val screenshotDraft = mutableStateListOf<Uri>()

    suspend fun loadScreenshots(appId: String): List<ByteArray> = repository.loadScreenshots(appId)

    private suspend fun uploadScreenshots(appId: String) {
        if (screenshotDraft.isEmpty()) return
        val picked = screenshotDraft.toList()
        runCatching {
            val shots = withContext(Dispatchers.IO) { picked.map { compressScreenshot(appContext, it) } }
            repository.saveScreenshots(appId, shots).getOrThrow()
        }.onSuccess { screenshotDraft.clear() }
            .onFailure { _messages.tryEmit("The app was saved, but its screenshots were not: ${it.localizedMessage}") }
    }

    fun publishAppOrRelease(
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
        publisherNameOverride: String = "",
        iconUrl: String = "",
        onDone: () -> Unit = {}
    ) {
        if (name.isBlank() || packageName.isBlank() || versionName.isBlank()) {
            _messages.tryEmit("App name, package name, and version name are required.")
            return
        }
        val key = "publish:$packageName"
        val job = viewModelScope.launch {
            val title = "Publishing $name"
            showTask(key, Task(title, "Preparing…", -1, upload = true))
            var downloadUrl = apkUrl
            val picked = apkDraft?.takeIf { it.first == packageName.trim() }
            if (picked != null) {
                downloadUrl = runCatching {
                    StoreFiles.upload(appContext, picked.second, picked.first) { percent ->
                        showTask(key, Task(title, "Uploading", percent, upload = true))
                    }
                }.getOrElse {
                        val reason = it.localizedMessage ?: "Upload failed."
                        _messages.tryEmit("Not published. $reason Choose the APK and try again.")
                        endTask(key, "$name was not published", reason)
                        return@launch
                    }
            }
            showTask(key, Task(title, "Saving…", -1, upload = true))
            val res = repository.publishAppOrRelease(
                existingAppId = existingAppId,
                name = name,
                packageName = packageName,
                category = category,
                channel = channel,
                visibility = visibility,
                description = description,
                versionName = versionName,
                versionCode = versionCode,
                minSdk = minSdk,
                sizeBytes = sizeBytes,
                releaseNotes = releaseNotes,
                apkUrl = downloadUrl,
                sha256 = sha256,
                accentHex = accentHex,
                forceUpdate = forceUpdate,
                isAdmin = isAdminFlag.value,
                publisherNameOverride = publisherNameOverride,
                iconUrl = iconUrl
            )
            res.onSuccess { appId ->
                apkDraft = null
                uploadScreenshots(appId)
                if (isAdminFlag.value) {
                    _messages.tryEmit("Published $name v$versionName ($channel).")
                    if (_profile.value?.notifyReleases == true && visibility == "STORE") {
                        UpdateNotifier.notifyNewUpdate(
                            appContext,
                            appId,
                            name,
                            versionName,
                            releaseNotes
                        )
                    }
                    repository.recordAnalyticsEvent("UPDATE_NOTIFIED", appId, channel)
                } else {
                    _messages.tryEmit("Submitted $name v$versionName for admin approval.")
                }
                endTask(
                    key,
                    if (isAdminFlag.value) "$name published" else "$name sent for review",
                    "Version $versionName"
                )
                onDone()
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Failed to publish release.")
                endTask(key, "$name was not published", err.localizedMessage ?: "Failed to publish release.")
            }
        }
        job.invokeOnCompletion { endTask(key) }
    }

    fun rollbackRelease(appId: String, release: AppRelease) {
        viewModelScope.launch {
            repository.rollbackAppToRelease(appId, release)
                .onSuccess { _messages.tryEmit("Rolled back to v${release.versionName}.") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Rollback failed.") }
        }
    }

    fun approveApp(app: ManagedApp) {
        if (!isAdminFlag.value) return
        viewModelScope.launch {
            repository.reviewAppSubmission(app.id, approve = true)
                .onSuccess {
                    _messages.tryEmit("Approved ${app.name} — now live in Store.")
                    if (_profile.value?.notifyReleases == true) {
                        UpdateNotifier.notifyNewUpdate(
                            appContext,
                            app.id,
                            app.name,
                            app.latestVersionName,
                            app.releaseNotes
                        )
                    }
                    repository.recordAnalyticsEvent("UPDATE_NOTIFIED", app.id, app.channel)
                }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Approval failed.") }
        }
    }

    fun rejectApp(app: ManagedApp, reason: String) {
        if (!isAdminFlag.value) return
        viewModelScope.launch {
            repository.reviewAppSubmission(app.id, approve = false, reviewNote = reason)
                .onSuccess { _messages.tryEmit("Rejected ${app.name}.") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Rejection failed.") }
        }
    }

    fun deleteApp(appId: String, appName: String) {
        viewModelScope.launch {
            repository.deleteApp(appId)
                .onSuccess { _messages.tryEmit("Removed $appName from catalog.") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Delete failed.") }
        }
    }

    fun setUserSuspended(targetUid: String, suspend: Boolean) {
        if (!isAdminFlag.value) return
        viewModelScope.launch {
            repository.setUserBanned(targetUid, suspend)
                .onSuccess { _messages.tryEmit(if (suspend) "User banned and their apps hidden." else "User unbanned.") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Action failed.") }
        }
    }

    fun removeUser(targetUid: String) {
        if (!isAdminFlag.value) return
        viewModelScope.launch {
            repository.removeUser(targetUid)
                .onSuccess { _messages.tryEmit("User and their apps removed.") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Could not remove the user.") }
        }
    }

    fun setAppBanned(app: ManagedApp, banned: Boolean) {
        if (!isAdminFlag.value) return
        viewModelScope.launch {
            repository.setAppBanned(app.id, banned)
                .onSuccess {
                    _messages.tryEmit(if (banned) "Banned ${app.name}." else "Unbanned ${app.name}. Approve it to put it back.")
                }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Action failed.") }
        }
    }

    fun setUserAdminRole(targetUid: String, email: String, grant: Boolean) {
        viewModelScope.launch {
            repository.setAdminRole(targetUid, email, grant)
                .onSuccess { _messages.tryEmit(if (grant) "Admin role granted." else "Admin role revoked.") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Role update failed.") }
        }
    }

    fun updateCrashStatus(reportId: String, status: CrashStatus) {
        viewModelScope.launch {
            repository.updateCrashStatus(reportId, status)
                .onSuccess { _messages.tryEmit("Marked as ${status.label}.") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Status update failed.") }
        }
    }

    fun deleteCrashReport(reportId: String) {
        viewModelScope.launch {
            repository.deleteCrashReport(reportId)
                .onSuccess { _messages.tryEmit("Error log removed.") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Delete failed.") }
        }
    }

    fun cancelAllListeners() {
        userStreamsJob?.cancel()
        adminStreamsJob?.cancel()
        releasesJob?.cancel()
        activeDownloadJobs.values.forEach { it.cancel() }
        activeDownloadJobs.clear()
    }

    private fun unwrapToError(error: Throwable, fallback: String): UiState.Error {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        return UiState.Error(root.message ?: fallback)
    }

    override fun onCleared() {
        cancelAllListeners()
        super.onCleared()
    }
}
