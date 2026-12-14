package com.microide.app.di

import androidx.compose.runtime.staticCompositionLocalOf
import com.microide.core.common.logging.Logger
import com.microide.core.common.logging.NoOpLogger
import com.microide.core.common.time.EpochClock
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
}

val LocalAppGraph = staticCompositionLocalOf<AppGraph> {
    error("AppGraph not provided — wrap the app in CompositionLocalProvider(LocalAppGraph provides graph)")
}
