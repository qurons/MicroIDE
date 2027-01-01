package com.microide.app.di

import androidx.compose.runtime.staticCompositionLocalOf
import com.microide.app.designsystem.ThemeMode
import com.microide.app.navigation.Navigator
import com.microide.core.common.i18n.AppLanguage
import com.microide.core.common.logging.Logger
import com.microide.core.common.logging.NoOpLogger
import com.microide.core.common.profile.UserProfile
import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.DeviceKind
import com.microide.core.common.result.NetworkKind
import com.microide.core.common.security.AuthTokens
import com.microide.core.common.security.InMemorySecureTokenStore
import com.microide.core.common.security.SecureTokenStore
import com.microide.core.common.time.EpochClock
import com.microide.core.db.InMemoryPreferences
import com.microide.core.db.MicroIdeDatabase
import com.microide.core.db.Preferences
import com.microide.feature.build.api.BuildApi
import com.microide.feature.build.api.BuildApiUnavailableException
import com.microide.feature.build.api.BuildDto
import com.microide.feature.build.api.BuildLockedDependency
import com.microide.feature.build.api.BuildLogDto
import com.microide.feature.build.api.InMemoryBuildApi
import com.microide.feature.build.api.KtorBuildApi
import com.microide.feature.build.api.SourceSnapshotDto
import com.microide.feature.build.offline.OfflineBuildOrchestrator
import com.microide.feature.build.offline.ToolchainRunner
import com.microide.feature.build.ui.BuildSessionState
import com.microide.feature.build.workflow.BuildWorkflow
import com.microide.feature.catalog.BoardApi
import com.microide.feature.catalog.BoardCache
import com.microide.feature.catalog.BoardConfig
import com.microide.feature.catalog.BoardRepository
import com.microide.feature.catalog.BoardSelection
import com.microide.feature.catalog.DemoBoardApi
import com.microide.feature.catalog.InMemoryBoardCache
import com.microide.feature.catalog.KtorBoardApi
import com.microide.feature.catalog.ProjectDraft
import com.microide.feature.catalog.SqlDelightBoardCache
import com.microide.feature.catalog.library.DemoLibraryApi
import com.microide.feature.catalog.library.InMemoryLibraryCache
import com.microide.feature.catalog.library.KtorLibraryApi
import com.microide.feature.catalog.library.LibraryApi
import com.microide.feature.catalog.library.LibraryRepository
import com.microide.feature.catalog.library.ProjectLibraryManager
import com.microide.feature.editor.integration.EditorSessionState
import com.microide.feature.files.InMemoryProjectFileStore
import com.microide.feature.files.ProjectFileStore
import com.microide.feature.project.PersistentProjectRepository
import com.microide.feature.project.ProjectRepository
import com.microide.feature.sync.InMemoryLocalProjectStore
import com.microide.feature.sync.KtorProjectApi
import com.microide.feature.sync.LocalProjectStore
import com.microide.feature.sync.ProjectApi
import com.microide.feature.sync.ProjectSnapshot
import com.microide.feature.sync.ProjectSyncEngine
import com.microide.feature.sync.SqlDelightLocalProjectStore
import com.microide.feature.sync.SyncUnavailableException
import com.microide.feature.sync.auth.AuthApi
import com.microide.feature.sync.auth.KtorAuthApi
import com.microide.feature.sync.update.AppUpdateChecker
import com.microide.feature.sync.update.KtorAppUpdateChecker
import com.microide.feature.usb.UsbDeviceSource
import com.microide.feature.usb.catalog.UsbSerialChipsetCatalog
import com.microide.feature.usb.model.UsbDeviceDescriptor
import com.microide.feature.usb.monitor.SerialMonitor
import com.microide.feature.usb.monitor.SerialSessionState
import com.microide.feature.usb.serial.EchoLoopbackTransport
import com.microide.feature.usb.serial.SerialSettings
import com.microide.feature.usb.serial.SerialTransport
import com.microide.feature.usb.upload.EspSerialUploader
import com.microide.feature.usb.upload.FirmwareArtifact
import com.microide.feature.usb.upload.Avr109Uploader
import com.microide.feature.usb.upload.Stk500Uploader
import com.microide.feature.usb.upload.Stk500v2Uploader
import com.microide.feature.usb.upload.UploadProtocol
import com.microide.feature.usb.upload.UploadEvent
import com.microide.feature.usb.upload.UploadOptions
import com.microide.feature.usb.upload.UploadResult
import com.microide.feature.usb.upload.UploaderRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SelectedUsbDevice(val deviceName: String, val label: String)

/**
 * Manual, dependency-free app graph (MI-012). Constructed once at startup (Android: MainActivity;
 * iOS: MainViewController) and provided to the composition via [LocalAppGraph].
 */
class AppGraph(
    val logger: Logger = NoOpLogger,
    private val clock: EpochClock = EpochClock.System,
    private val database: MicroIdeDatabase? = null,
    private val boardApiBaseUrl: String? = null,
    private val boardApiOverride: BoardApi? = null,
    private val boardCacheOverride: BoardCache? = null,
    val tokenStore: SecureTokenStore = InMemorySecureTokenStore(),
    private val libraryApiOverride: LibraryApi? = null,
    private val fileStoreOverride: ProjectFileStore? = null,
    val preferences: Preferences = InMemoryPreferences(),
    private val authApiOverride: AuthApi? = null,
    private val serialTransportFactory: ((deviceName: String) -> SerialTransport)? = null,
    val usbDeviceSource: UsbDeviceSource? = null,
    val toolchainRunner: ToolchainRunner? = null,
    val appVersionCode: Int = 1,
    private val updateCheckerOverride: AppUpdateChecker? = null,
) {
    /** Backend version-policy checker (`/api/v1/system/info`) driving Force / Optional Update UI. */
    val updateChecker: AppUpdateChecker? by lazy {
        updateCheckerOverride ?: boardApiBaseUrl?.let { KtorAppUpdateChecker.create(it) }
    }
    /** Application-scoped navigation stack (survives rotation & integrates with Android BackHandler). */
    val navigator: Navigator = Navigator()

    /** App-scoped coroutine scope so Code, Build, Flash, and Serial jobs survive bottom-tab switches. */
    val workspaceScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Persistent IDE workspace sessions shared across Code ↔ Build ↔ Serial tab switches. */
    val editorSession: EditorSessionState = EditorSessionState()
    val buildSession: BuildSessionState = BuildSessionState()
    val serialSession: SerialSessionState = SerialSessionState()

    /** Offline local compilation orchestrator when a platform [ToolchainRunner] is injected. */
    val offlineOrchestrator: OfflineBuildOrchestrator? by lazy {
        toolchainRunner?.let(::OfflineBuildOrchestrator)
    }

    /** Default loopback serial monitor; swaps to real Android USB serial once a USB board is attached. */
    val serialMonitor: SerialMonitor by lazy { SerialMonitor(EchoLoopbackTransport(), clock) }

    private val _attachedUsbDevices = MutableStateFlow<List<UsbDeviceDescriptor>>(emptyList())
    val attachedUsbDevices: StateFlow<List<UsbDeviceDescriptor>> = _attachedUsbDevices.asStateFlow()

    private val _selectedUsbDevice = MutableStateFlow<SelectedUsbDevice?>(null)
    val selectedUsbDevice: StateFlow<SelectedUsbDevice?> = _selectedUsbDevice.asStateFlow()

    private val _activeSerialMonitor = MutableStateFlow(serialMonitor)
    val activeSerialMonitor: StateFlow<SerialMonitor> = _activeSerialMonitor.asStateFlow()

    /** Keeps Home, USB Devices, Serial Monitor, and Build/Flash synced to one live USB state. */
    fun updateAttachedUsbDevices(devices: List<UsbDeviceDescriptor>) {
        _attachedUsbDevices.value = devices
        val current = _selectedUsbDevice.value
        if (current != null && devices.none { it.name == current.deviceName }) {
            _selectedUsbDevice.value = null
            _activeSerialMonitor.value = serialMonitor
        }
        val preferred = devices.firstOrNull { it.hasPermission && UsbSerialChipsetCatalog.identify(it).isSerialCandidate }
            ?: devices.firstOrNull { it.hasPermission }
        if (preferred != null && _selectedUsbDevice.value?.deviceName != preferred.name) {
            connectUsbDevice(preferred.name, preferred.displayLabel())
        }
    }

    /** Connects [SerialMonitor] to a real attached & authorized Android USB board (CP210x/CH340/FTDI/CDC-ACM). */
    fun connectUsbDevice(deviceName: String, label: String) {
        _selectedUsbDevice.value = SelectedUsbDevice(deviceName, label)
        val factory = serialTransportFactory ?: return
        _activeSerialMonitor.value = SerialMonitor(factory(deviceName), clock)
    }

    /** Flashes a compiled [FirmwareArtifact] to an attached USB board (auto-discovering & requesting permission if needed). */
    suspend fun flashFirmwareToSelectedDevice(
        artifact: FirmwareArtifact,
        onStage: (String) -> Unit = {},
    ): AppResult<String> {
        val factory = serialTransportFactory
            ?: return AppResult.failure(AppError.Unsupported("usb_serial_transport"))

        val attached = _attachedUsbDevices.value
        val candidateDesc = _selectedUsbDevice.value?.let { sel ->
            attached.firstOrNull { it.name == sel.deviceName }
        } ?: attached.firstOrNull { UsbSerialChipsetCatalog.identify(it).isSerialCandidate }
            ?: attached.firstOrNull()

        if (candidateDesc != null && !candidateDesc.hasPermission) {
            usbDeviceSource?.requestPermission(candidateDesc)
            return AppResult.failure(
                AppError.Device(
                    DeviceKind.PERMISSION_DENIED,
                    "USB permission requested for ${candidateDesc.id.format()} — tap Allow, then tap Flash again",
                ),
            )
        }

        val targetName = candidateDesc?.name ?: _selectedUsbDevice.value?.deviceName ?: ""
        val targetLabel = candidateDesc?.displayLabel() ?: _selectedUsbDevice.value?.label ?: "USB board"

        val registry = UploaderRegistry(listOf(EspSerialUploader(), Stk500Uploader(), Stk500v2Uploader(), Avr109Uploader()))
        val uploader = when (val res = registry.resolve(artifact)) {
            is UploaderRegistry.Resolution.Supported -> res.uploader
            is UploaderRegistry.Resolution.UnsupportedProtocol ->
                return AppResult.failure(AppError.Unsupported("upload_protocol_${artifact.boardFqbn}"))
            is UploaderRegistry.Resolution.NoUploaderForProtocol ->
                return AppResult.failure(AppError.Unsupported("uploader_${res.protocol.name.lowercase()}"))
        }

        val monitor = _activeSerialMonitor.value
        val wasRealSerialConnected = monitor.transport !is EchoLoopbackTransport && monitor.state.value.isConnected
        val savedSerialSettings = monitor.state.value.settings
        if (wasRealSerialConnected) {
            onStage("Pausing Serial Monitor to release USB port…")
            runCatching { monitor.disconnect() }
        }

        var portName = targetName
        if (uploader.protocol == UploadProtocol.AVR_AVR109) {
            onStage("Resetting $targetLabel into its bootloader (1200 bps touch)…")
            portName = touchAndAwaitBootloader(factory, targetName)
        }

        val transport = factory(portName)
        return try {
            onStage("Opening USB serial ($targetLabel)…")
            val opened = transport.open(SerialSettings.DEFAULT)
            if (opened is AppResult.Failure) return opened

            val result = uploader.upload(transport, artifact, UploadOptions()) { event ->
                when (event) {
                    is UploadEvent.Started -> onStage("Starting ${event.protocol.displayName} (${event.totalBytes} B)…")
                    UploadEvent.Handshaking -> onStage("Syncing bootloader…")
                    is UploadEvent.Progress -> onStage("Flashing ${(event.fraction * 100).toInt()}% (${event.sentBytes}/${event.totalBytes} B)…")
                    UploadEvent.Verifying -> onStage("Verifying flash checksum…")
                    UploadEvent.Rebooting -> onStage("Rebooting board…")
                    is UploadEvent.Succeeded -> onStage("Flashed ${event.bytesSent} bytes")
                    is UploadEvent.Failed -> onStage("Failed: ${event.error.code}")
                }
            }
            when (result) {
                is UploadResult.Success -> AppResult.success("Flashed ${result.bytesSent} bytes to $targetLabel")
                is UploadResult.Cancelled -> AppResult.failure(AppError.Device(DeviceKind.DISCONNECTED, "Upload cancelled"))
                is UploadResult.Failure -> {
                    val isEspNative = candidateDesc?.id?.vendorId == 0x303A && candidateDesc.id.productId == 0x1001
                    if (isEspNative) {
                        AppResult.failure(
                            AppError.Device(
                                DeviceKind.IO,
                                "ESP32-S3 Native USB (303A:1001): switch cable to COM port OR hold BOOT → press RST → release BOOT, then tap Flash again.",
                            ),
                        )
                    } else {
                        AppResult.failure(result.error)
                    }
                }
            }
        } finally {
            runCatching { transport.close() }
            if (wasRealSerialConnected) {
                runCatching { monitor.connect(workspaceScope, savedSerialSettings) }
            }
        }
    }

    /**
     * ATmega32U4 boards (Leonardo, Micro…) enter the Caterina bootloader when their CDC port is opened at
     * 1200 bps and closed. The board then re-enumerates as a new USB device with a bootloader PID for ~8 s.
     * Returns that new device's name, or [targetName] when none shows up (e.g. the user double-tapped RESET
     * already); the AVR109 uploader then reports a clear "bootloader not responding" error.
     */
    private suspend fun touchAndAwaitBootloader(factory: (String) -> SerialTransport, targetName: String): String {
        val before = _attachedUsbDevices.value.map { it.name }.toSet()
        val touch = factory(targetName)
        runCatching {
            if (touch.open(SerialSettings.DEFAULT.copy(baudRate = 1200)) is AppResult.Success) {
                touch.setControlLines(dtr = false, rts = false)
            }
        }
        runCatching { touch.close() }
        var permissionRequested = false
        repeat(BOOTLOADER_WAIT_STEPS) {
            delay(BOOTLOADER_POLL_MS)
            val fresh = _attachedUsbDevices.value.firstOrNull { it.name !in before }
            if (fresh != null) {
                if (!fresh.hasPermission) {
                    if (!permissionRequested) usbDeviceSource?.requestPermission(fresh)
                    permissionRequested = true
                } else {
                    return fresh.name
                }
            }
        }
        return targetName
    }

    /** Refreshes short-lived JWT access token via `/api/v1/auth/refresh` so Cloud Builds never fail with HTTP 401. */
    suspend fun refreshSessionIfPossible(): Boolean {
        val existing = tokenStore.read() ?: return false
        if (existing.accessToken.startsWith(DEMO_TOKEN_PREFIX)) return false
        val api = authApi ?: return false
        return when (val res = api.refresh(existing.refreshToken)) {
            is AppResult.Success -> {
                tokenStore.save(res.value)
                _sessionActive.value = true
                activeBuildWorkflow()
                true
            }
            is AppResult.Failure -> false
        }
    }

    /** Demo/offline build workflow (MI-118). */
    val buildWorkflow: BuildWorkflow by lazy { BuildWorkflow(InMemoryBuildApi()) }

    /** Backend auth API client (`/api/v1/auth/token`, MI-103). */
    val authApi: AuthApi? by lazy {
        authApiOverride ?: boardApiBaseUrl?.let { KtorAuthApi.create(it) }
    }

    private val _sessionActive = MutableStateFlow(tokenStore.read() != null)
    val sessionActive: StateFlow<Boolean> = _sessionActive.asStateFlow()

    /** Signs in via the dev `/api/v1/auth/token` endpoint and persists tokens in [tokenStore]. */
    suspend fun signIn(userId: String): AppResult<AuthTokens> {
        val api = authApi ?: return AppResult.Failure(AppError.Network(NetworkKind.OFFLINE))
        return when (val result = api.login(userId)) {
            is AppResult.Success -> {
                tokenStore.save(result.value)
                _sessionActive.value = true
                result
            }
            is AppResult.Failure -> result
        }
    }

    /** Registers a new account via `/api/v1/auth/register`, stores tokens in [tokenStore], and syncs profile. */
    suspend fun signUp(
        email: String,
        password: String,
        displayName: String,
        username: String,
    ): AppResult<AuthTokens> {
        val api = authApi ?: return AppResult.Failure(AppError.Network(NetworkKind.OFFLINE))
        return when (val result = api.register(email, password, displayName, username)) {
            is AppResult.Success -> {
                tokenStore.save(result.value.tokens)
                result.value.profile?.let { saveUserProfile(it) }
                _sessionActive.value = true
                AppResult.Success(result.value.tokens)
            }
            is AppResult.Failure -> result
        }
    }

    /** Signs in via `/api/v1/auth/login` with email/username + password, stores tokens, and syncs profile. */
    suspend fun signInWithPassword(
        emailOrUsername: String,
        password: String,
    ): AppResult<AuthTokens> {
        val api = authApi ?: return AppResult.Failure(AppError.Network(NetworkKind.OFFLINE))
        return when (val result = api.loginWithPassword(emailOrUsername, password)) {
            is AppResult.Success -> {
                tokenStore.save(result.value.tokens)
                result.value.profile?.let { saveUserProfile(it) }
                _sessionActive.value = true
                AppResult.Success(result.value.tokens)
            }
            is AppResult.Failure -> result
        }
    }

    /** Pushes local profile changes to `/api/v1/auth/profile` when a live cloud session is active. */
    suspend fun syncProfileToCloud(profile: UserProfile) {
        val token = tokenStore.read()?.accessToken ?: return
        if (token.startsWith(DEMO_TOKEN_PREFIX)) return
        runCatching { authApi?.updateProfile(token, profile) }
    }

    /** Permanently deletes the signed-in cloud account and wipes local stored tokens (Play/App Store compliance). */
    suspend fun deleteCloudAccount(): AppResult<Unit> {
        val existing = tokenStore.read()
        if (existing != null && !existing.accessToken.startsWith(DEMO_TOKEN_PREFIX)) {
            val api = authApi ?: return AppResult.Failure(AppError.Network(NetworkKind.OFFLINE))
            val res = api.deleteAccount(existing.accessToken)
            if (res is AppResult.Failure) return res
        }
        tokenStore.clear()
        saveUserProfile(UserProfile())
        _sessionActive.value = false
        return AppResult.Success(Unit)
    }

    /** Explicit offline demo fallback when developing without a running backend server. */
    fun signInOfflineDemo(userId: String) {
        tokenStore.save(AuthTokens("$DEMO_TOKEN_PREFIX$userId", "demo-refresh-$userId"))
        _sessionActive.value = true
    }

    /** Revokes refresh token best-effort on backend and wipes hardware-backed [tokenStore]. */
    suspend fun signOut() {
        val existing = tokenStore.read()
        if (existing != null && !existing.accessToken.startsWith(DEMO_TOKEN_PREFIX)) {
            runCatching { authApi?.revoke(existing.refreshToken) }
        }
        tokenStore.clear()
        _sessionActive.value = false
    }

    private var cachedLiveWorkflowToken: String? = null
    private var cachedLiveWorkflow: BuildWorkflow? = null
    private val _activeBuildWorkflowFlow = MutableStateFlow(buildWorkflow)
    val activeBuildWorkflowFlow: StateFlow<BuildWorkflow> = _activeBuildWorkflowFlow.asStateFlow()

    /**
     * Returns a persistent Ktor-backed [BuildWorkflow] when signed in with real backend JWT (reused across
     * bottom-bar tab switches so running builds, logs, and compiled artifacts are never reset), else offline demo workflow.
     */
    fun activeBuildWorkflow(): BuildWorkflow {
        val token = tokenStore.read()?.accessToken
        if (token == null || token.startsWith(DEMO_TOKEN_PREFIX) || boardApiBaseUrl == null) {
            cachedLiveWorkflowToken = null
            cachedLiveWorkflow = null
            if (_activeBuildWorkflowFlow.value !== buildWorkflow) {
                _activeBuildWorkflowFlow.value = buildWorkflow
            }
            return buildWorkflow
        }
        val existing = cachedLiveWorkflow
        if (existing != null && cachedLiveWorkflowToken == token) {
            if (_activeBuildWorkflowFlow.value !== existing) {
                _activeBuildWorkflowFlow.value = existing
            }
            return existing
        }
        val created = buildWorkflow(token)
        cachedLiveWorkflowToken = token
        cachedLiveWorkflow = created
        _activeBuildWorkflowFlow.value = created
        return created
    }

    fun buildWorkflow(bearerToken: String, apiOverride: BuildApi? = null): BuildWorkflow {
        val api = apiOverride
            ?: boardApiBaseUrl?.let { KtorBuildApi.create(it, bearerToken) }
            ?: object : BuildApi {
                private fun unavailable(): Nothing =
                    throw BuildApiUnavailableException("backend baseUrl not configured")
                override suspend fun uploadSource(zipBytes: ByteArray): SourceSnapshotDto = unavailable()
                override suspend fun create(
                    boardFqbn: String,
                    sourceRef: String,
                    idempotencyKey: String?,
                    lockedDependencies: List<BuildLockedDependency>,
                ): BuildDto = unavailable()
                override suspend fun status(buildId: String): BuildDto = unavailable()
                override suspend fun logs(buildId: String): List<BuildLogDto> = unavailable()
                override suspend fun cancel(buildId: String): Unit = unavailable()
                override suspend fun downloadArtifact(buildId: String): ByteArray = unavailable()
            }
        return BuildWorkflow(api)
    }

    /** Project file store (MI-021/MI-022). Android injects app-private AtomicDiskProjectFileStore. */
    val fileStore: ProjectFileStore by lazy { fileStoreOverride ?: InMemoryProjectFileStore() }

    /** Persistent project repository (MI-020/021): survives app restarts via platform [preferences]. */
    val projectRepository: ProjectRepository by lazy {
        PersistentProjectRepository(
            readJson = { preferences.getString(PREF_PROJECTS_REGISTRY) },
            writeJson = { preferences.putString(PREF_PROJECTS_REGISTRY, it) },
        )
    }

    /** Local project sync store (MI-021 / MI-141) backed by SQLDelight when [database] is provided. */
    val localProjectStore: LocalProjectStore by lazy {
        database?.let { SqlDelightLocalProjectStore(it, clock) } ?: InMemoryLocalProjectStore()
    }

    fun projectSyncEngine(bearerToken: String, apiOverride: ProjectApi? = null): ProjectSyncEngine {
        val api = apiOverride
            ?: boardApiBaseUrl?.let { KtorProjectApi.create(it, bearerToken) }
            ?: object : ProjectApi {
                override suspend fun list(): List<ProjectSnapshot> =
                    throw SyncUnavailableException("backend baseUrl not configured")
                override suspend fun push(snapshot: ProjectSnapshot, remoteId: String?): ProjectSnapshot =
                    throw SyncUnavailableException("backend baseUrl not configured")
            }
        return ProjectSyncEngine(api, localProjectStore)
    }

    /** Board catalog (MI-042 / MI-042f). */
    val boardRepository: BoardRepository by lazy {
        val api = boardApiOverride ?: boardApiBaseUrl?.let { KtorBoardApi.create(it) } ?: DemoBoardApi()
        val cache = boardCacheOverride ?: database?.let { SqlDelightBoardCache(it) } ?: InMemoryBoardCache()
        BoardRepository(api, cache)
    }

    private val libraryCache = InMemoryLibraryCache()

    /** Library catalog (MI-132). */
    val libraryRepository: LibraryRepository by lazy {
        val api = libraryApiOverride ?: boardApiBaseUrl?.let { KtorLibraryApi.create(it) } ?: DemoLibraryApi()
        LibraryRepository(api, libraryCache)
    }

    /** Active project dependency manager producing the resolved lockfile forwarded to cloud builds (MI-132). */
    val libraryManager: ProjectLibraryManager by lazy { ProjectLibraryManager(libraryRepository) }

    /**
     * Seeds offline board + library caches on first app launch so offline users immediately see
     * Arduino Uno R3, ESP32-S3, and the 6 curated embedded libraries even before connecting to a backend.
     */
    fun seedOfflineCatalogIfEmpty() {
        val db = database
        if (db != null && db.boardQueries.count().executeAsOne() == 0L) {
            SqlDelightBoardCache(db).saveAll(DemoBoardApi.defaultBoards())
        }
        if (libraryCache.readAll().isEmpty()) {
            libraryCache.replaceAll(DemoLibraryApi.defaultLibraries())
        }
    }

    /** Seeds a starter project on first launch so Home & Projects immediately reflect the workspace sketch. */
    fun seedDefaultProjectIfEmpty() {
        if (projectRepository.listRecent().isEmpty()) {
            projectRepository.create(
                id = "starter-esp32s3",
                name = "SmartGreenhouse_S3",
                boardFqbn = "esp32:esp32:esp32s3",
                description = "ESP32-S3 telemetry blink starter sketch",
                nowMillis = clock.nowMillis(),
            )
        }
    }

    /** Persistent UI appearance mode (`DARK` / `LIGHT` / `SYSTEM`). */
    fun readThemeMode(): ThemeMode =
        preferences.getString(PREF_THEME_MODE)
            ?.let { raw -> ThemeMode.entries.firstOrNull { it.name == raw } }
            ?: ThemeMode.SYSTEM

    fun saveThemeMode(mode: ThemeMode) {
        preferences.putString(PREF_THEME_MODE, mode.name)
    }

    /** First-launch language selection completion flag persisted across restarts. */
    fun isLanguageSelected(): Boolean =
        preferences.getString(PREF_LANGUAGE_SELECTED) == "true"

    fun markLanguageSelected() {
        preferences.putString(PREF_LANGUAGE_SELECTED, "true")
    }

    /** First-launch animated onboarding completion flag persisted across restarts. */
    fun isOnboardingCompleted(): Boolean =
        preferences.getString(PREF_ONBOARDING_COMPLETED) == "true"

    fun markOnboardingCompleted() {
        preferences.putString(PREF_ONBOARDING_COMPLETED, "true")
    }

    fun resetOnboarding() {
        preferences.putString(PREF_ONBOARDING_COMPLETED, "false")
    }

    /** Persistent UI language (21 global languages), defaulting to device system locale (with English fallback). */
    private val _language = MutableStateFlow(
        preferences.getString(PREF_LANGUAGE)?.let { AppLanguage.fromCode(it) } ?: AppLanguage.systemDefault(),
    )
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    fun saveLanguage(lang: AppLanguage) {
        preferences.putString(PREF_LANGUAGE, lang.code)
        _language.value = lang
    }

    /** Persistent local developer profile (avatar color, display name, handle, role, organization). */
    private val _userProfile = MutableStateFlow(readUserProfile())
    val userProfile: StateFlow<UserProfile> = _userProfile.asStateFlow()

    private fun readUserProfile(): UserProfile = UserProfile(
        displayName = preferences.getString(PREF_PROFILE_NAME) ?: "Embedded Developer",
        username = preferences.getString(PREF_PROFILE_USERNAME) ?: "microide_dev",
        email = preferences.getString(PREF_PROFILE_EMAIL) ?: "",
        role = preferences.getString(PREF_PROFILE_ROLE) ?: "Hardware & Firmware Engineer",
        organization = preferences.getString(PREF_PROFILE_ORG) ?: "MicroIDE Lab",
        avatarColorIndex = (preferences.getLong(PREF_PROFILE_COLOR) ?: 0L).toInt().coerceIn(0, 4),
    )

    fun saveUserProfile(profile: UserProfile) {
        val clean = profile.copy(
            displayName = profile.displayName.trim().ifEmpty { "Embedded Developer" },
            username = profile.username.trim().removePrefix("@").ifEmpty { "microide_dev" },
            email = profile.email.trim(),
            role = profile.role.trim().ifEmpty { "Hardware & Firmware Engineer" },
            organization = profile.organization.trim().ifEmpty { "MicroIDE Lab" },
            avatarColorIndex = profile.avatarColorIndex.coerceIn(0, 4),
        )
        preferences.putString(PREF_PROFILE_NAME, clean.displayName)
        preferences.putString(PREF_PROFILE_USERNAME, clean.username)
        preferences.putString(PREF_PROFILE_EMAIL, clean.email)
        preferences.putString(PREF_PROFILE_ROLE, clean.role)
        preferences.putString(PREF_PROFILE_ORG, clean.organization)
        preferences.putLong(PREF_PROFILE_COLOR, clean.avatarColorIndex.toLong())
        _userProfile.value = clean
    }

    private val _activeProjectDraft = MutableStateFlow(
        ProjectDraft(
            id = "draft-1",
            name = "SmartGreenhouse_S3",
            boardFqbn = preferences.getString(PREF_BOARD_FQBN),
        ),
    )

    val activeProjectDraft: StateFlow<ProjectDraft> = _activeProjectDraft.asStateFlow()

    fun applyBoardConfig(config: BoardConfig): ProjectDraft {
        val updated = _activeProjectDraft.value.copy(
            boardFqbn = config.fqbn,
            boardOptions = config.selections,
        )
        _activeProjectDraft.value = updated
        preferences.putString(PREF_BOARD_FQBN, config.fqbn)
        return updated
    }

    suspend fun selectBoard(config: BoardConfig): AppResult<ProjectDraft> {
        val board = when (val detail = boardRepository.detail(config.fqbn)) {
            is AppResult.Success -> detail.value
            is AppResult.Failure -> return detail
        }
        val result = BoardSelection.select(_activeProjectDraft.value, config, board)
        if (result is AppResult.Success) {
            _activeProjectDraft.value = result.value
            preferences.putString(PREF_BOARD_FQBN, config.fqbn)
        }
        return result
    }

    private companion object {
        /** Caterina stays in the bootloader ~8 s; poll for the re-enumerated port within that window. */
        const val BOOTLOADER_WAIT_STEPS = 40
        const val BOOTLOADER_POLL_MS = 200L

        const val PREF_THEME_MODE = "ui.theme_mode"
        const val PREF_LANGUAGE_SELECTED = "ui.language_selected"
        const val PREF_ONBOARDING_COMPLETED = "ui.onboarding_completed"
        const val PREF_LANGUAGE = "ui.language"
        const val PREF_BOARD_FQBN = "workspace.board_fqbn"
        const val PREF_PROJECTS_REGISTRY = "workspace.projects_json"
        const val PREF_PROFILE_NAME = "profile.display_name"
        const val PREF_PROFILE_USERNAME = "profile.username"
        const val PREF_PROFILE_EMAIL = "profile.email"
        const val PREF_PROFILE_ROLE = "profile.role"
        const val PREF_PROFILE_ORG = "profile.org"
        const val PREF_PROFILE_COLOR = "profile.avatar_color"
        const val DEMO_TOKEN_PREFIX = "demo-local-"
    }
}

val LocalAppGraph = staticCompositionLocalOf<AppGraph> {
    error("AppGraph not provided — wrap the app in CompositionLocalProvider(LocalAppGraph provides graph)")
}
