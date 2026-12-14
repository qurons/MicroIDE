package com.microide.feature.usb.monitor

import com.microide.core.common.time.EpochClock

/**
 * Bounded, timestamped serial log store (MI-122). Owns the memory-safety guarantees the acceptance criteria
 * demand — a hard [maxEntries] cap with oldest-first eviction and a running [dropped] counter (backpressure
 * evidence) — plus pause accounting and text export. Pure and clock-injectable so all of it is unit-testable
 * without a device or coroutines.
 */
class SerialLogBuffer(
    private val clock: EpochClock = EpochClock.System,
    val maxEntries: Int = DEFAULT_MAX_ENTRIES,
) {
    private val entries = ArrayDeque<SerialLogEntry>()

    /** Total entries evicted because the buffer was full. */
    var dropped: Int = 0
        private set

    /** Bytes discarded while paused (a paused monitor does not append, so data is not silently lost). */
    var pausedDroppedBytes: Int = 0
        private set

    fun append(direction: RxTx, raw: ByteArray) {
        entries.addLast(SerialLogEntry(clock.nowMillis(), direction, raw))
        while (entries.size > maxEntries) {
            entries.removeFirst()
            dropped++
        }
    }

    fun recordPausedBytes(count: Int) {
        pausedDroppedBytes += count
    }

    fun clear() {
        entries.clear()
        dropped = 0
        pausedDroppedBytes = 0
    }

    fun snapshot(): List<SerialLogEntry> = entries.toList()

    fun size(): Int = entries.size

    /** Plain-text export: `hh:mm:ss.mmm RX <line>` per entry (ASCII). */
    fun exportAscii(): String = buildString {
        for (entry in entries) {
            append(formatTime(entry.timeMillis))
            append(' ')
            append(entry.direction.name)
            append(' ')
            append(entry.ascii())
            append('\n')
        }
    }

    private fun formatTime(millis: Long): String {
        val secondsOfDay = (millis / 1000) % 86400
        val h = secondsOfDay / 3600
        val m = (secondsOfDay % 3600) / 60
        val s = secondsOfDay % 60
        val ms = millis % 1000
        return "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}:" +
            "${s.toString().padStart(2, '0')}.${ms.toString().padStart(3, '0')}"
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 5000
    }
}
