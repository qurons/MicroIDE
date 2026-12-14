package com.microide.app.di

import androidx.compose.runtime.staticCompositionLocalOf
import com.microide.core.common.logging.Logger
import com.microide.core.common.logging.NoOpLogger
import com.microide.core.common.time.EpochClock
import com.microide.core.db.MicroIdeDatabase
import com.microide.feature.build.api.InMemoryBuildApi
import com.microide.feature.build.workflow.BuildWorkflow
import com.microide.feature.catalog.BoardApi
import com.microide.feature.catalog.BoardCache
import com.microide.feature.catalog.BoardRepository
import com.microide.feature.catalog.DemoBoardApi
import com.microide.feature.catalog.InMemoryBoardCache
import com.microide.feature.catalog.KtorBoardApi
import com.microide.feature.catalog.SqlDelightBoardCache
import com.microide.feature.files.InMemoryProjectFileStore
import com.microide.feature.files.ProjectFileStore
import com.microide.feature.usb.monitor.SerialMonitor
import com.microide.feature.usb.serial.EchoLoopbackTransport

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
) {
    /**
     * Serial monitor controller. Backed by [EchoLoopbackTransport] for the PoC (no USB host in CI);
     * production swaps in `CdcAcmSerialTransport` for the selected device once MI-121 hardware lands.
     */
    val serialMonitor: SerialMonitor by lazy { SerialMonitor(EchoLoopbackTransport(), clock) }

    /**
     * Mobile build workflow (MI-118). Uses the in-memory demo [InMemoryBuildApi] so the flow runs without a
     * server; production injects a Ktor HTTP client against the MI-114 Build API.
     */
    val buildWorkflow: BuildWorkflow by lazy { BuildWorkflow(InMemoryBuildApi()) }

    /** Project file store (MI-022). In-memory for the PoC; real app-private/SAF storage lands with MI-021. */
    val fileStore: ProjectFileStore by lazy { InMemoryProjectFileStore() }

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
}

val LocalAppGraph = staticCompositionLocalOf<AppGraph> {
    error("AppGraph not provided — wrap the app in CompositionLocalProvider(LocalAppGraph provides graph)")
}
