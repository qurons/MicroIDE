package com.microide.app.di

import androidx.compose.runtime.staticCompositionLocalOf
import com.microide.app.designsystem.ThemeMode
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
import com.microide.feature.build.local.SketchSource
import com.microide.feature.build.workflow.BuildEngine
import com.microide.feature.build.workflow.BuildWorkflow
import com.microide.feature.catalog.BoardApi
import com.microide.feature.catalog.BoardCache
import com.microide.feature.catalog.BoardConfig
import com.microide.feature.catalog.BoardRepository
import com.microide.feature.catalog.BoardSelection
import com.microide.feature.catalog.InMemoryBoardCache
import com.microide.feature.catalog.KtorBoardApi
import com.microide.feature.catalog.ProjectDraft
import com.microide.feature.catalog.SqlDelightBoardCache
import com.microide.feature.catalog.boards.BoardDefinitions
import com.microide.feature.catalog.boards.OfflineFirstBoardApi
import com.microide.feature.catalog.library.DemoLibraryApi
import com.microide.feature.catalog.library.InMemoryLibraryCache
import com.microide.feature.catalog.library.KtorLibraryApi
import com.microide.feature.catalog.library.LibraryApi
import com.microide.feature.catalog.library.LibraryRepository
import com.microide.feature.catalog.library.ProjectLibraryManager
import com.microide.feature.files.FileNode
import com.microide.feature.files.FileResult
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
import com.microide.feature.usb.UsbConnectionHub
import com.microide.feature.usb.UsbDeviceSource
import com.microide.feature.usb.monitor.SerialMonitor
import com.microide.feature.usb.serial.EchoLoopbackTransport
import com.microide.feature.usb.serial.SerialSettings
import com.microide.feature.usb.serial.SerialTransport
import com.microide.feature.usb.serial.Parity
import com.microide.feature.usb.serial.StopBits
import com.microide.feature.usb.upload.Avr109Uploader
import com.microide.feature.usb.upload.EspSerialUploader
import com.microide.feature.usb.upload.FirmwareArtifact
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
import kotlinx.coroutines.launch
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
    /** App-lifetime platform USB source (Android: started AndroidUsbDeviceSource); feeds [usbHub]. */
    usbDeviceSource: UsbDeviceSource? = null,
    /** Builds the on-device compiler engine (Android: LocalBuildOrchestrator + AndroidToolchainManager). */
    private val localBuildEngineFactory: ((AppGraph) -> BuildEngine)? = null,
    /** Platform MD5 used to verify ESP flash writes (Android: MessageDigest). */
    private val md5: ((ByteArray) -> ByteArray)? = null,
) {
    /** Long-lived scope for app-wide observers (USB hub). */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * Single source of truth for attached USB devices (spec Task 3.3): Devices, Serial Monitor and Build all
     * observe this hub; a detached board is automatically deselected.
     */
    val usbHub: UsbConnectionHub = UsbConnectionHub(appScope).also { hub ->
        usbDeviceSource?.let(hub::bind)
    }

    /** Default loopback serial monitor; swaps to real Android USB CDC-ACM once a USB board is selected. */
    val serialMonitor: SerialMonitor by lazy { SerialMonitor(EchoLoopbackTransport(), clock) }

    private val _selectedUsbDevice = MutableStateFlow<SelectedUsbDevice?>(null)
    val selectedUsbDevice: StateFlow<SelectedUsbDevice?> = _selectedUsbDevice.asStateFlow()

    private val _activeSerialMonitor = MutableStateFlow(serialMonitor)
    val activeSerialMonitor: StateFlow<SerialMonitor> = _activeSerialMonitor.asStateFlow()

    init {
        appScope.launch {
            usbHub.currentDevices.collect { devices ->
                val selected = _selectedUsbDevice.value
                if (selected != null && devices.none { it.name == selected.deviceName }) {
                    // Board unplugged: clear the selection everywhere and fall back to the loopback monitor.
                    _selectedUsbDevice.value = null
                    runCatching { _activeSerialMonitor.value.disconnect() }
                    _activeSerialMonitor.value = serialMonitor
                } else if (selected == null) {
                    // Exactly one authorized board attached: select it so every screen agrees immediately.
                    devices.singleOrNull { it.hasPermission }?.let { connectUsbDevice(it.name, it.displayLabel()) }
                }
            }
        }
    }

    /** Connects [SerialMonitor] to a real attached & authorized Android USB board. */
    fun connectUsbDevice(deviceName: String, label: String) {
        if (_selectedUsbDevice.value?.deviceName == deviceName) return
        _selectedUsbDevice.value = SelectedUsbDevice(deviceName, label)
        val factory = serialTransportFactory ?: return
        _activeSerialMonitor.value = SerialMonitor(factory(deviceName), clock)
    }

    /** On-device compiler, or null when this platform/build has none (iOS, tests). */
    val localBuildEngine: BuildEngine? by lazy { localBuildEngineFactory?.invoke(this) }

    private val _preferOfflineBuild = MutableStateFlow(preferences.getString(PREF_BUILD_OFFLINE) != "false")
    val preferOfflineBuild: StateFlow<Boolean> = _preferOfflineBuild.asStateFlow()

    fun setPreferOfflineBuild(offline: Boolean) {
        _preferOfflineBuild.value = offline
        preferences.putString(PREF_BUILD_OFFLINE, offline.toString())
    }

    /** Offline engine when available and preferred, otherwise the cloud workflow. */
    fun activeBuildEngine(): BuildEngine =
        localBuildEngine?.takeIf { _preferOfflineBuild.value } ?: activeBuildWorkflow()

    /** Saved project files as sketch sources for the offline build. */
    fun projectSketchSources(): List<SketchSource> {
        val tree = (fileStore.tree() as? FileResult.Ok)?.value.orEmpty()
        fun walk(nodes: List<FileNode>): List<FileNode> = nodes.flatMap { if (it.isDirectory) walk(it.children) else listOf(it) }
        return walk(tree).mapNotNull { node ->
            val text = (fileStore.read(node.path) as? FileResult.Ok)?.value ?: return@mapNotNull null
            SketchSource(node.path.pathString, text)
        }
    }

    /**
     * Flashes a compiled [FirmwareArtifact] to the currently selected & authorized USB board (MI-123/124/125 +
     * offline build spec Step 4). Picks STK500v1 / STK500v2 / AVR109 / esptool from the artifact, opens the port
     * at the board's bootloader baud, and performs the ATmega32U4 1200 bps touch + re-enumeration when needed.
     */
    suspend fun flashFirmwareToSelectedDevice(
        artifact: FirmwareArtifact,
        onStage: (String) -> Unit = {},
    ): AppResult<String> {
        val device = _selectedUsbDevice.value
            ?: return AppResult.failure(AppError.Device(DeviceKind.NOT_FOUND, "Select an authorized USB board in Devices first"))
        val factory = serialTransportFactory
            ?: return AppResult.failure(AppError.Unsupported("usb_serial_transport"))

        val board = BoardDefinitions.find(artifact.boardFqbn)
        val flashSize = when (activeProjectDraft.value.boardOptions["FlashSize"]) {
            "8MB" -> 8; "16MB" -> 16; "2MB" -> 2; else -> 4
        } * 1024 * 1024
        val registry = UploaderRegistry(
            listOf(EspSerialUploader(md5 = md5, flashSizeBytes = flashSize), Stk500Uploader(), Stk500v2Uploader(), Avr109Uploader()),
        )
        val uploader = when (val res = registry.resolve(artifact)) {
            is UploaderRegistry.Resolution.Supported -> res.uploader
            is UploaderRegistry.Resolution.UnsupportedProtocol ->
                return AppResult.failure(AppError.Unsupported("upload_protocol_${artifact.boardFqbn}"))
            is UploaderRegistry.Resolution.NoUploaderForProtocol ->
                return AppResult.failure(AppError.Unsupported("uploader_${res.protocol.name.lowercase()}"))
        }
        val isEsp = uploader.protocol == UploadProtocol.ESP_SERIAL
        val bootBaud = if (isEsp) 115_200 else artifact.uploadSpeed ?: board?.upload?.speed ?: 115_200
        val options = UploadOptions(baudRate = if (isEsp) artifact.uploadSpeed ?: 921_600 else bootBaud)

        // The serial monitor holds the port; release it so the uploader can claim the interface.
        runCatching { _activeSerialMonitor.value.disconnect() }

        var targetName = device.deviceName
        if (uploader.protocol == UploadProtocol.AVR_AVR109) {
            onStage("1200 bps touch: resetting ${device.label} into its bootloader…")
            targetName = touchAndAwaitBootloader(device.deviceName, factory)
                ?: return AppResult.failure(AppError.Device(DeviceKind.NOT_FOUND, "Bootloader port did not appear. Double-tap RESET and retry."))
        }

        val transport = factory(targetName)
        return try {
            onStage("Opening USB serial (${device.label}) @ $bootBaud baud…")
            val opened = transport.open(SerialSettings(bootBaud, 8, Parity.NONE, StopBits.ONE))
            if (opened is AppResult.Failure) return opened

            val result = uploader.upload(transport, artifact, options) { event ->
                when (event) {
                    is UploadEvent.Started -> onStage("Starting ${event.protocol.displayName} (${event.totalBytes} B)…")
                    UploadEvent.Handshaking -> onStage("Syncing bootloader…")
                    is UploadEvent.Progress -> onStage("Flashing ${(event.fraction * 100).toInt()}% (${event.sentBytes}/${event.totalBytes} B)…")
                    UploadEvent.Verifying -> onStage("Verifying flash…")
                    UploadEvent.Rebooting -> onStage("Rebooting board…")
                    is UploadEvent.Succeeded -> onStage("Flashed ${event.bytesSent} bytes")
                    is UploadEvent.Failed -> onStage("Failed: ${event.error.code}")
                }
            }
            when (result) {
                is UploadResult.Success -> AppResult.success("Flashed ${result.bytesSent} bytes to ${device.label}")
                is UploadResult.Cancelled -> AppResult.failure(AppError.Device(DeviceKind.DISCONNECTED, "Upload cancelled"))
                is UploadResult.Failure -> AppResult.failure(result.error)
            }
        } finally {
            runCatching { transport.close() }
        }
    }

    /**
     * ATmega32U4 bootloader entry: open at 1200 baud and close (Caterina watches for this), then wait for the
     * bootloader to enumerate as a new USB device and ask for permission on it. Returns its device name.
     */
    private suspend fun touchAndAwaitBootloader(deviceName: String, factory: (String) -> SerialTransport): String? {
        val before = usbHub.currentDevices.value.map { it.name }.toSet()
        val touch = factory(deviceName)
        runCatching {
            touch.open(SerialSettings(1200, 8, Parity.NONE, StopBits.ONE))
            delay(100)
        }
        runCatching { touch.close() }
        repeat(BOOTLOADER_WAIT_STEPS) {
            delay(250)
            val candidate = usbHub.currentDevices.value.firstOrNull { it.name !in before }
            if (candidate != null) {
                if (!candidate.hasPermission) usbHub.requestPermission(candidate)
                repeat(BOOTLOADER_WAIT_STEPS) {
                    if (usbHub.find(candidate.name)?.hasPermission == true) return candidate.name
                    delay(250)
                }
                return null
            }
        }
        // Some hosts keep the same device node; fall back to it.
        return usbHub.find(deviceName)?.name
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

    /** Returns live Ktor-backed [BuildWorkflow] when signed in with real backend JWT, else offline demo workflow. */
    fun activeBuildWorkflow(): BuildWorkflow {
        val token = tokenStore.read()?.accessToken
        return if (token != null && !token.startsWith(DEMO_TOKEN_PREFIX) && boardApiBaseUrl != null) {
            buildWorkflow(token)
        } else {
            buildWorkflow
        }
    }

    fun buildWorkflow(bearerToken: String, apiOverride: BuildApi? = null): BuildWorkflow {
        val api = apiOverride
            ?: boardApiBaseUrl?.let { KtorBuildApi.create(it, bearerToken) }
            ?: object : BuildApi {
                private fun unavailable(): Nothing =
                    throw BuildApiUnavailableException("backend baseUrl not configured")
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
        // Offline-first: the 18 built-in boards are always listed; backend boards are merged in when reachable.
        val api = boardApiOverride ?: OfflineFirstBoardApi(boardApiBaseUrl?.let { KtorBoardApi.create(it) })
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
        val builtIn = BoardDefinitions.catalogBoards()
        if (db != null && db.boardQueries.count().executeAsOne() < builtIn.size) {
            SqlDelightBoardCache(db).saveAll(builtIn)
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

    /** First-launch animated onboarding completion flag persisted across restarts. */
    fun isOnboardingCompleted(): Boolean =
        preferences.getString(PREF_ONBOARDING_COMPLETED) == "true"

    fun markOnboardingCompleted() {
        preferences.putString(PREF_ONBOARDING_COMPLETED, "true")
    }

    fun resetOnboarding() {
        preferences.putString(PREF_ONBOARDING_COMPLETED, "false")
    }

    /** Persistent UI language (`UZ` / `RU` / `EN`), defaulting to Uzbek (`UZ`). */
    private val _language = MutableStateFlow(AppLanguage.fromCode(preferences.getString(PREF_LANGUAGE)))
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
        const val PREF_THEME_MODE = "ui.theme_mode"
        const val PREF_ONBOARDING_COMPLETED = "ui.onboarding_completed"
        const val PREF_LANGUAGE = "ui.language"
        const val PREF_BOARD_FQBN = "workspace.board_fqbn"
        const val PREF_BUILD_OFFLINE = "build.prefer_offline"
        const val BOOTLOADER_WAIT_STEPS = 40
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
