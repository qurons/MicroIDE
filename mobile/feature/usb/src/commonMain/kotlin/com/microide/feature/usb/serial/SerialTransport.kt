package com.microide.feature.usb.serial

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.DeviceKind
import com.microide.core.common.result.map
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Byte-stream serial transport contract (MI-121) — the mobile-side realisation of TAD §10.1
 * [DeviceTransport]. UI / higher layers depend only on this, so the framing, settings and driver logic are
 * testable against a fake (see [EchoLoopbackTransport]) and the Android framework adapter can be swapped
 * for vendor drivers without touching callers.
 */
interface SerialTransport {
    val isOpen: Boolean

    /** Configure line settings and acquire the interface. */
    suspend fun open(settings: SerialSettings): AppResult<Unit>

    /** Write bytes to the device. Fails with [DeviceKind.NOT_FOUND] when not open. */
    suspend fun write(bytes: ByteArray): AppResult<Unit>

    /** Toggle hardware modem control lines (DTR/RTS) for ESP32/Arduino auto-reset into bootloader mode. */
    suspend fun setControlLines(dtr: Boolean, rts: Boolean): AppResult<Unit> = AppResult.success(Unit)

    /** Received bytes, emitted as they arrive; completes on [close]. */
    val incoming: Flow<ByteArray>

    /** Release the interface and close the connection; must be safe to call more than once. */
    suspend fun close()
}

/**
 * Loopback fake: every [write] is echoed straight back to [incoming]. Used to prove the two-way exchange and
 * a clean disconnect at the contract level, since this environment has no USB host (TAD §14 fake transport).
 */
class EchoLoopbackTransport : SerialTransport {

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    override val incoming: Flow<ByteArray> = _incoming.asSharedFlow()

    private var _open = false
    override val isOpen: Boolean get() = _open

    override suspend fun open(settings: SerialSettings): AppResult<Unit> =
        SerialSettings.validate(settings).map { _open = true }

    override suspend fun write(bytes: ByteArray): AppResult<Unit> {
        if (!_open) {
            return AppResult.failure(AppError.Device(DeviceKind.NOT_FOUND, "transport not open"))
        }
        _incoming.emit(bytes)
        return AppResult.success(Unit)
    }

    override suspend fun close() {
        _open = false
    }
}
