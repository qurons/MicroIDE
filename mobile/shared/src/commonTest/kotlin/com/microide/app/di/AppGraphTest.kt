package com.microide.app.di

import com.microide.core.common.logging.NoOpLogger
import com.microide.core.common.time.EpochClock
import kotlin.test.Test
import kotlin.test.assertSame

class AppGraphTest {

    @Test
    fun exposesProvidedLogger() {
        val graph = AppGraph(logger = NoOpLogger)
        assertSame(NoOpLogger, graph.logger)
    }

    @Test
    fun serialMonitorIsCreatedLazilyAsSingleton() {
        val graph = AppGraph(logger = NoOpLogger, clock = EpochClock { 0L })
        // Same instance across accesses (graph-lifetime singleton, not per-screen rebuild).
        assertSame(graph.serialMonitor, graph.serialMonitor)
    }
}
