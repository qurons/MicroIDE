package com.microide.feature.usb.monitor

import com.microide.core.common.result.AppResult
import com.microide.core.common.result.errorOrNull
import com.microide.core.common.time.EpochClock
import com.microide.feature.usb.serial.ByteFormatter
import com.microide.feature.usb.serial.LineEnding
import com.microide.feature.usb.serial.SerialFrameDecoder
import com.microide.feature.usb.serial.SerialSettings
import com.microide.feature.usb.serial.SerialTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Drives the Serial Monitor (MI-122) over a [SerialTransport]. It frames incoming bytes into timestamped
 * [SerialLogEntry] rows via [SerialLogBuffer] (bounded, with drop accounting for backpressure), supports
 * pause/resume, ASCII/HEX display, TX (text or hex) with a line terminator, clear and export — and reflects
 * a device disconnect as [MonitorStatus.DISCONNECTED].
 *
 * The transport is injected, so this is exercised in tests with [com.microide.feature.usb.serial.EchoLoopbackTransport]
 * (no USB host needed here); production wiring connects a real `CdcAcmSerialTransport`.
 */
class SerialMonitor(
    val transport: SerialTransport,
    private val clock: EpochClock = EpochClock.System,
    val maxEntries: Int = SerialLogBuffer.DEFAULT_MAX_ENTRIES,
) {
    private val buffer = SerialLogBuffer(clock, maxEntries)
    private val decoder = SerialFrameDecoder()

    private val _state = MutableStateFlow(SerialMonitorUiState())
    val state: StateFlow<SerialMonitorUiState> = _state.asStateFlow()

    private var collectJob: Job? = null

    suspend fun connect(scope: CoroutineScope, settings: SerialSettings): AppResult<Unit> {
        val result = transport.open(settings)
        if (result is AppResult.Failure) {
            _state.update { it.copy(status = MonitorStatus.ERROR, error = result.error) }
            return result
        }
        _state.update { it.copy(status = MonitorStatus.CONNECTED, settings = settings, error = null) }
        collectJob?.cancel()
        collectJob = scope.launch {
            transport.incoming.collect { onIncoming(it) }
            // Flow completed → transport closed or device unplugged.
            _state.update { it.copy(status = MonitorStatus.DISCONNECTED) }
        }
        return result
    }

    suspend fun send(text: String, txMode: TxMode, lineEnding: LineEnding): AppResult<Unit> {
        val payload = when (txMode) {
            TxMode.TEXT -> AppResult.success(ByteFormatter.encodeText(text))
            TxMode.HEX -> ByteFormatter.encodeHex(text)
        }
        if (payload is AppResult.Failure) return payload

        val bytes = (payload as AppResult.Success).value
        val framed = lineEnding.appendTo(bytes)
        val write = transport.write(framed)
        return if (write.isSuccess) {
            buffer.append(RxTx.TX, bytes)
            publish()
            write
        } else {
            _state.update { it.copy(status = MonitorStatus.DISCONNECTED, error = write.errorOrNull()) }
            write
        }
    }

    fun togglePause() = _state.update { it.copy(paused = !it.paused) }

    fun setDisplayMode(mode: DisplayMode) = _state.update { it.copy(displayMode = mode) }

    fun clear() {
        buffer.clear()
        publish()
    }

    fun export(): String = buffer.exportAscii()

    suspend fun disconnect() {
        collectJob?.cancel()
        collectJob = null
        transport.close()
        _state.update { it.copy(status = MonitorStatus.DISCONNECTED) }
    }

    private fun onIncoming(bytes: ByteArray) {
        if (_state.value.paused) {
            buffer.recordPausedBytes(bytes.size)
            publish()
            return
        }
        for (line in decoder.feedRaw(bytes)) buffer.append(RxTx.RX, line)
        publish()
    }

    private fun publish() {
        _state.update {
            it.copy(
                entries = buffer.snapshot(),
                dropped = buffer.dropped,
                pausedDroppedBytes = buffer.pausedDroppedBytes,
            )
        }
    }
}
