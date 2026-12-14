package com.microide.feature.usb.monitor

import com.microide.core.common.time.EpochClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SerialLogBufferTest {

    private fun clock(start: Long = 0, step: Long = 1) = object {
        var t = start
        val asClock: EpochClock = EpochClock { t.also { t += step } }
    }

    private fun line(s: String) = s.encodeToByteArray()

    @Test
    fun appendsWithIncreasingTimestamps() {
        val c = clock()
        val buffer = SerialLogBuffer(c.asClock, maxEntries = 10)
        buffer.append(RxTx.RX, line("a"))
        buffer.append(RxTx.TX, line("b"))
        val snap = buffer.snapshot()
        assertEquals(2, snap.size)
        assertEquals(RxTx.RX, snap[0].direction)
        assertEquals(0L, snap[0].timeMillis)
        assertEquals(1L, snap[1].timeMillis)
    }

    @Test
    fun evictsOldestAndCountsDropped() {
        val buffer = SerialLogBuffer(clock().asClock, maxEntries = 3)
        listOf("1", "2", "3", "4", "5").forEach { buffer.append(RxTx.RX, line(it)) }
        assertEquals(3, buffer.size())
        assertEquals(2, buffer.dropped)
        assertEquals(listOf("3", "4", "5"), buffer.snapshot().map { it.ascii() })
    }

    @Test
    fun tracksPausedBytesAndClearResets() {
        val buffer = SerialLogBuffer(clock().asClock, maxEntries = 3)
        buffer.append(RxTx.RX, line("x"))
        buffer.recordPausedBytes(128)
        assertEquals(128, buffer.pausedDroppedBytes)
        buffer.clear()
        assertEquals(0, buffer.size())
        assertEquals(0, buffer.dropped)
        assertEquals(0, buffer.pausedDroppedBytes)
    }

    @Test
    fun exportHasTimeDirectionAndText() {
        // 01:02:03.004 from epoch millis
        val fixed = EpochClock { (1 * 3600 + 2 * 60 + 3) * 1000L + 4 }
        val buffer = SerialLogBuffer(fixed, maxEntries = 3)
        buffer.append(RxTx.TX, line("hello"))
        val out = buffer.exportAscii()
        assertTrue(out.startsWith("01:02:03.004 TX hello"), "got: $out")
    }
}
