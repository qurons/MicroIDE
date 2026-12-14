package com.microide.feature.usb.monitor

import com.microide.core.common.time.EpochClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * MI-160 Performance Profiling baseline for Serial Monitor high-throughput stability:
 * streams 50,000 lines at 115200-baud burst cadence and verifies bounded memory (5,000-line cap)
 * and exact backpressure drop accounting.
 */
class SerialLogBufferPerformanceTest {

    @Test
    fun `50000-line serial burst stays bounded at 5000 entries without stalls`() {
        var tick = 1_700_000_000_000L
        val clock = EpochClock { tick++ }
        val buffer = SerialLogBuffer(clock = clock, maxEntries = SerialLogBuffer.DEFAULT_MAX_ENTRIES)

        val totalLines = 50_000
        val mark = TimeSource.Monotonic.markNow()
        for (i in 0 until totalLines) {
            buffer.append(RxTx.RX, "telemetry seq=$i temp=24.5C vbat=3.71V".encodeToByteArray())
        }
        val elapsed = mark.elapsedNow()

        assertEquals(SerialLogBuffer.DEFAULT_MAX_ENTRIES, buffer.size())
        assertEquals(totalLines - SerialLogBuffer.DEFAULT_MAX_ENTRIES, buffer.dropped)
        assertEquals("telemetry seq=45000 temp=24.5C vbat=3.71V", buffer.snapshot().first().ascii())
        assertEquals("telemetry seq=49999 temp=24.5C vbat=3.71V", buffer.snapshot().last().ascii())
        assertTrue(elapsed < 3.seconds, "50k serial line burst took $elapsed")
    }
}
