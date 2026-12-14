package com.microide.feature.usb.monitor

import com.microide.core.common.time.EpochClock
import com.microide.feature.usb.serial.EchoLoopbackTransport
import com.microide.feature.usb.serial.LineEnding
import com.microide.feature.usb.serial.SerialSettings
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SerialMonitorTest {

    private val zeroClock = EpochClock { 0L }

    @Test
    fun sendProducesTwoWayExchange() = runTest {
        val monitor = SerialMonitor(EchoLoopbackTransport(), zeroClock)
        assertTrue(monitor.connect(this, SerialSettings.DEFAULT).isSuccess)
        runCurrent()

        monitor.send("ping", TxMode.TEXT, LineEnding.LF)
        runCurrent()

        val entries = monitor.state.value.entries
        assertEquals(2, entries.size)
        assertEquals(RxTx.TX, entries[0].direction)
        assertEquals("ping", entries[0].ascii())
        assertEquals(RxTx.RX, entries[1].direction)
        assertEquals("ping", entries[1].ascii())
        monitor.disconnect()
    }

    @Test
    fun pausedDropsIncomingBytes() = runTest {
        val monitor = SerialMonitor(EchoLoopbackTransport(), zeroClock)
        monitor.connect(this, SerialSettings.DEFAULT)
        runCurrent()
        monitor.togglePause()

        monitor.send("dropped", TxMode.TEXT, LineEnding.LF)
        runCurrent()

        val state = monitor.state.value
        assertTrue(state.paused)
        // TX is still recorded locally, but the echoed RX is discarded while paused.
        assertEquals(0, state.entries.count { it.direction == RxTx.RX })
        assertEquals(1, state.entries.count { it.direction == RxTx.TX })
        assertEquals(8, state.pausedDroppedBytes) // "dropped" + LF
        monitor.disconnect()
    }

    @Test
    fun clearResetsEntries() = runTest {
        val monitor = SerialMonitor(EchoLoopbackTransport(), zeroClock)
        monitor.connect(this, SerialSettings.DEFAULT)
        runCurrent()
        monitor.send("hi", TxMode.TEXT, LineEnding.LF)
        runCurrent()
        assertTrue(monitor.state.value.entries.isNotEmpty())

        monitor.clear()
        assertEquals(0, monitor.state.value.entries.size)
        monitor.disconnect()
    }

    @Test
    fun disconnectSetsStatus() = runTest {
        val monitor = SerialMonitor(EchoLoopbackTransport(), zeroClock)
        monitor.connect(this, SerialSettings.DEFAULT)
        runCurrent()
        assertEquals(MonitorStatus.CONNECTED, monitor.state.value.status)
        monitor.disconnect()
        runCurrent()
        assertEquals(MonitorStatus.DISCONNECTED, monitor.state.value.status)
    }
}
