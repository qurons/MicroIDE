package com.microide.app.di

import androidx.compose.runtime.staticCompositionLocalOf
import com.microide.core.common.logging.Logger
import com.microide.core.common.logging.NoOpLogger
import com.microide.core.common.result.AppResult
import com.microide.core.common.security.InMemorySecureTokenStore
import com.microide.core.common.security.SecureTokenStore
import com.microide.core.common.time.EpochClock
import com.microide.core.db.MicroIdeDatabase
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
import com.microide.feature.usb.monitor.SerialMonitor
import com.microide.feature.usb.serial.EchoLoopbackTransport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manual, dependency-free app graph (MI-012). Constructed once at startup (Android: from the Application;
 * iOS: at the root view controller) and provided to the composition via [LocalAppGraph]. Feature screens
 * resolve their dependencies from here rather than building them inline, so wiring is centralised and
 * swappable for tests. Chosen over Koin / kotlin-inject for now — see ADR-0009.
 *
 * [database] (built via [com.microide.core.db.newDatabase]) switches the board cache to the SQLDelight-backed
 * store; [boardApiBaseUrl] switches the board transport to the real Ktor client against the MI-041 API. Both
 * are optional so tests / offline demos fall back to in-memory + [DemoBoardApi].
 *
 * Heavy or stateful objects are created lazily so the graph stays cheap to construct.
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
) {
    /**
     * Serial monitor controller. Backed by [EchoLoopbackTransport] for the PoC (no USB host in CI);
     * production swaps in `CdcAcmSerialTransport` for the selected device once MI-121 hardware lands.
     */
    val serialMonitor: SerialMonitor by lazy { SerialMonitor(EchoLoopbackTransport(), clock) }

    /**
     * Mobile build workflow (MI-118). Uses the in-memory demo [InMemoryBuildApi] so the PoC flow runs without
     * a server; authenticated callers use [buildWorkflow] to target the live MI-114/MI-115 Build API.
     */
    val buildWorkflow: BuildWorkflow by lazy { BuildWorkflow(InMemoryBuildApi()) }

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

    /** Project file store (MI-021/MI-022). Android injects app-private AtomicDiskProjectFileStore; tests default to in-memory. */
    val fileStore: ProjectFileStore by lazy { fileStoreOverride ?: InMemoryProjectFileStore() }

    /** Project repository (MI-020, SPEC-PROJ-001 APPROVED): recent projects, manifest validation, templates. */
    val projectRepository: ProjectRepository by lazy { InMemoryProjectRepository() }

    /**
     * Local project sync store (MI-021 / MI-141). Persists to SQLDelight (`local_project`) when [database]
     * is provided; falls back to in-memory for tests and offline demos.
     */
    val localProjectStore: LocalProjectStore by lazy {
        database?.let { SqlDelightLocalProjectStore(it, clock) } ?: InMemoryLocalProjectStore()
    }

    /**
     * Builds a [ProjectSyncEngine] bound to [localProjectStore] and the MI-140 backend API (MI-141).
     * Uses [KtorProjectApi] against [boardApiBaseUrl] with [bearerToken] when configured; degrades cleanly
     * to [com.microide.feature.sync.SyncState.Offline] when no backend URL is set.
     */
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

    /**
     * Board catalog (MI-042 / MI-042f). Transport: [KtorBoardApi] against [boardApiBaseUrl] when set, else
     * [DemoBoardApi] (seeded like the backend, runs offline). Cache: [SqlDelightBoardCache] over [database]
     * when provided (persists across restarts), else [InMemoryBoardCache]. [boardApiOverride] /
     * [boardCacheOverride] let tests inject fakes.
     */
    val boardRepository: BoardRepository by lazy {
        val api = boardApiOverride ?: boardApiBaseUrl?.let { KtorBoardApi.create(it) } ?: DemoBoardApi()
        val cache = boardCacheOverride ?: database?.let { SqlDelightBoardCache(it) } ?: InMemoryBoardCache()
        BoardRepository(api, cache)
    }

    /** Library catalog (MI-132): Ktor against `/api/v1/libraries` when baseUrl set, else Demo + cache. */
    val libraryRepository: LibraryRepository by lazy {
        val api = libraryApiOverride ?: boardApiBaseUrl?.let { KtorLibraryApi.create(it) } ?: DemoLibraryApi()
        LibraryRepository(api, InMemoryLibraryCache())
    }

    /** Active project dependency manager producing the resolved lockfile forwarded to cloud builds (MI-132). */
    val libraryManager: ProjectLibraryManager by lazy { ProjectLibraryManager(libraryRepository) }

    private val _activeProjectDraft = MutableStateFlow(ProjectDraft(id = "draft-1", name = "Untitled Sketch"))

    /**
     * Active in-memory project draft holding the selected board + validated options (MI-042oe follow-up)
     * until the full MI-020 project domain lands after SPEC-PROJ-001 approval.
     */
    val activeProjectDraft: StateFlow<ProjectDraft> = _activeProjectDraft.asStateFlow()

    /** Applies an already-validated [BoardConfig] (e.g. from BoardBrowserScreen) to [activeProjectDraft]. */
    fun applyBoardConfig(config: BoardConfig): ProjectDraft {
        val updated = _activeProjectDraft.value.copy(
            boardFqbn = config.fqbn,
            boardOptions = config.selections,
        )
        _activeProjectDraft.value = updated
        return updated
    }

    /**
     * Validates [config] against [boardRepository] and attaches it to [activeProjectDraft] on success.
     * Leaves the draft unchanged if the board is unknown or any option fails validation.
     */
    suspend fun selectBoard(config: BoardConfig): AppResult<ProjectDraft> {
        val board = when (val detail = boardRepository.detail(config.fqbn)) {
            is AppResult.Success -> detail.value
            is AppResult.Failure -> return detail
        }
        val result = BoardSelection.select(_activeProjectDraft.value, config, board)
        if (result is AppResult.Success) {
            _activeProjectDraft.value = result.value
        }
        return result
    }
}

val LocalAppGraph = staticCompositionLocalOf<AppGraph> {
    error("AppGraph not provided — wrap the app in CompositionLocalProvider(LocalAppGraph provides graph)")
}
