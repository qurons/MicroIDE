package com.microide.app.di

import androidx.compose.runtime.staticCompositionLocalOf
import com.microide.core.common.logging.Logger
import com.microide.core.common.logging.NoOpLogger
import com.microide.core.common.time.EpochClock
import com.microide.feature.build.api.InMemoryBuildApi
import com.microide.feature.build.workflow.BuildWorkflow
import com.microide.feature.catalog.BoardRepository
import com.microide.feature.catalog.DemoBoardApi
import com.microide.feature.catalog.InMemoryBoardCache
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
 * Heavy or stateful objects are created lazily so the graph stays cheap to construct.
 */
class AppGraph(
    val logger: Logger = NoOpLogger,
    private val clock: EpochClock = EpochClock.System,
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
     * Board catalog (MI-042). Backed by [DemoBoardApi] (seeded like the MI-040/MI-041 backend) with an
     * in-memory cache for the offline fallback; production injects a Ktor client against `/api/v1/boards`
     * and a SQLDelight-backed [com.microide.feature.catalog.BoardCache].
     */
    val boardRepository: BoardRepository by lazy { BoardRepository(DemoBoardApi(), InMemoryBoardCache()) }
}

val LocalAppGraph = staticCompositionLocalOf<AppGraph> {
    error("AppGraph not provided — wrap the app in CompositionLocalProvider(LocalAppGraph provides graph)")
}
