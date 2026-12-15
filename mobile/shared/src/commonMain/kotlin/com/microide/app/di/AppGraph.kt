package com.microide.app.di

import androidx.compose.runtime.staticCompositionLocalOf
import com.microide.app.designsystem.ThemeMode
import com.microide.core.common.logging.Logger
import com.microide.core.common.logging.NoOpLogger
import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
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
import com.microide.feature.files.InMemoryProjectFileStore
import com.microide.feature.files.ProjectFileStore
import com.microide.feature.project.InMemoryProjectRepository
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
import com.microide.feature.usb.monitor.SerialMonitor
import com.microide.feature.usb.serial.EchoLoopbackTransport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manual, dependency-free app graph (MI-012). Constructed once at startup (Android: from MainActivity;
 * iOS: at MainViewController) and provided to the composition via [LocalAppGraph].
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
) {
    /** Serial monitor controller (MI-122). */
    val serialMonitor: SerialMonitor by lazy { SerialMonitor(EchoLoopbackTransport(), clock) }

    /** Demo/offline build workflow (MI-118). */
    val buildWorkflow: BuildWorkflow by lazy { BuildWorkflow(InMemoryBuildApi()) }

    /** Backend auth API client (`/api/v1/auth/token`, MI-103). */
    val authApi: AuthApi? by lazy {
        authApiOverride ?: boardApiBaseUrl?.let { KtorAuthApi.create(it) }
    }

    private val _sessionActive = MutableStateFlow(tokenStore.read() != null)
    val sessionActive: StateFlow<Boolean> = _sessionActive.asStateFlow()

    /** Signs in via the live backend `/api/v1/auth/token` endpoint and persists tokens in [tokenStore]. */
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

    /**
     * Returns a live Ktor-backed [BuildWorkflow] when signed in with a real backend JWT and [boardApiBaseUrl]
     * is configured; otherwise returns the offline demo [buildWorkflow].
     */
    fun activeBuildWorkflow(): BuildWorkflow {
        val token = tokenStore.read()?.accessToken
        return if (token != null && !token.startsWith(DEMO_TOKEN_PREFIX) && boardApiBaseUrl != null) {
            buildWorkflow(token)
        } else {
            buildWorkflow
        }
    }

    /**
     * Builds a [BuildWorkflow] wired to the live MI-114/MI-115 backend via [KtorBuildApi] using [bearerToken].
     * Degrades cleanly to [com.microide.feature.build.workflow.BuildWorkflowState.Offline] when no backend URL
     * is configured.
     */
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

    /** Project repository (MI-020, SPEC-PROJ-001 APPROVED): recent projects, manifest validation, templates. */
    val projectRepository: ProjectRepository by lazy { InMemoryProjectRepository() }

    /** Local project sync store (MI-021 / MI-141) backed by SQLDelight when [database] is provided. */
    val localProjectStore: LocalProjectStore by lazy {
        database?.let { SqlDelightLocalProjectStore(it, clock) } ?: InMemoryLocalProjectStore()
    }

    /** Builds a [ProjectSyncEngine] bound to [localProjectStore] and `/api/v1/projects`. */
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

    /**
     * Seeds the persistent SQLDelight board cache on first app launch so offline users immediately see
     * Arduino Uno R3 and ESP32-S3 before connecting to a backend (MI-042 offline-first UX).
     */
    fun seedOfflineCatalogIfEmpty() {
        val db = database ?: return
        if (db.boardQueries.count().executeAsOne() == 0L) {
            SqlDelightBoardCache(db).saveAll(DemoBoardApi.defaultBoards())
        }
    }

    /** Library catalog (MI-132). */
    val libraryRepository: LibraryRepository by lazy {
        val api = libraryApiOverride ?: boardApiBaseUrl?.let { KtorLibraryApi.create(it) } ?: DemoLibraryApi()
        LibraryRepository(api, InMemoryLibraryCache())
    }

    /** Active project dependency manager producing the resolved lockfile forwarded to cloud builds (MI-132). */
    val libraryManager: ProjectLibraryManager by lazy { ProjectLibraryManager(libraryRepository) }

    /** Persistent UI appearance mode (`DARK` / `LIGHT` / `SYSTEM`). */
    fun readThemeMode(): ThemeMode =
        preferences.getString(PREF_THEME_MODE)
            ?.let { raw -> ThemeMode.entries.firstOrNull { it.name == raw } }
            ?: ThemeMode.SYSTEM

    fun saveThemeMode(mode: ThemeMode) {
        preferences.putString(PREF_THEME_MODE, mode.name)
    }

    private val _activeProjectDraft = MutableStateFlow(
        ProjectDraft(
            id = "draft-1",
            name = "Untitled Sketch",
            boardFqbn = preferences.getString(PREF_BOARD_FQBN),
        ),
    )

    val activeProjectDraft: StateFlow<ProjectDraft> = _activeProjectDraft.asStateFlow()

    /** Applies an already-validated [BoardConfig] (e.g. from BoardBrowserScreen) to [activeProjectDraft]. */
    fun applyBoardConfig(config: BoardConfig): ProjectDraft {
        val updated = _activeProjectDraft.value.copy(
            boardFqbn = config.fqbn,
            boardOptions = config.selections,
        )
        _activeProjectDraft.value = updated
        preferences.putString(PREF_BOARD_FQBN, config.fqbn)
        return updated
    }

    /** Validates [config] against [boardRepository] and attaches it to [activeProjectDraft] on success. */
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
        const val PREF_BOARD_FQBN = "workspace.board_fqbn"
        const val DEMO_TOKEN_PREFIX = "demo-local-"
    }
}

val LocalAppGraph = staticCompositionLocalOf<AppGraph> {
    error("AppGraph not provided — wrap the app in CompositionLocalProvider(LocalAppGraph provides graph)")
}
