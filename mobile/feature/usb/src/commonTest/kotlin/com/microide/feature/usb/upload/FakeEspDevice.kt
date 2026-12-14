package com.microide.feature.usb.upload

import com.microide.core.common.result.AppResult
import com.microide.feature.usb.serial.SerialSettings
import com.microide.feature.usb.serial.SerialTransport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * In-memory emulator of the Espressif serial ROM bootloader (MI-124 test double). It decodes each SLIP
 * request, validates the flash-block checksum the uploader computed, and emits the correct SLIP response so
 * the whole `sync → flash_begin → flash_write* → flash_end` sequence runs without hardware. Failure modes
 * (no SYNC reply, non-zero flash-write status) let tests exercise the error paths.
 *
 * Wire format mirrors [EspSerialUploader]: request header 16 bytes, response header 12 bytes.
 */
class FakeEspDevice(
    private val failSync: Boolean = false,
    private val failWriteStatus: Int = 0,
) : SerialTransport {

    override val isOpen: Boolean = true

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 512)
    override val incoming: Flow<ByteArray> = _incoming.asSharedFlow()

    override suspend fun open(settings: SerialSettings): AppResult<Unit> = AppResult.success(Unit)
    override suspend fun close() = Unit

    var syncCount = 0
        private set
    var beginCount = 0
        private set
    var writeCount = 0
        private set
    var endCount = 0
        private set
    var totalBytesWritten = 0
        private set
    var flashHandle = 0
        private set
    var sawReboot = false
        private set
    var lastChecksumValid = true
        private set

    override suspend fun write(bytes: ByteArray): AppResult<Unit> {
        val packet = SlipCodec.decodeRaw(bytes)
        if (packet.size < 16) return AppResult.success(Unit)
        val op = packet[1].toInt() and 0xFF
        val requestChecksum = packet.readIntAt(8)
        val data = packet.copyOfRange(16, packet.size)

        when (op) {
            OP_SYNC -> {
                syncCount++
                if (!failSync) respond(OP_SYNC, value = 0x07, status = 0)
                // failSync: emit nothing → uploader retries then reports not-responding
            }
            OP_FLASH_BEGIN -> {
                beginCount++
                flashHandle = 0x1234
                respond(OP_FLASH_BEGIN, flashHandle, 0)
            }
            OP_FLASH_WRITE -> {
                writeCount++
                val chunk = if (data.size > 16) data.copyOfRange(16, data.size) else ByteArray(0)
                totalBytesWritten += chunk.size
                lastChecksumValid = requestChecksum == xorChecksum(chunk)
                respond(OP_FLASH_WRITE, chunk.size, failWriteStatus)
            }
            OP_FLASH_END -> {
                endCount++
                sawReboot = data.isNotEmpty() && data.readIntAt(0) == 1
                respond(OP_FLASH_END, 0, 0)
            }
        }
        return AppResult.success(Unit)
    }

    private fun respond(op: Int, value: Int, status: Int, data: ByteArray = ByteArray(0)) {
        val header = ByteArray(12)
        header[0] = 0x01
        header[1] = op.toByte()
        header.writeShortAt(2, data.size)
        header.writeIntAt(4, value)
        header.writeIntAt(8, status)
        _incoming.tryEmit(SlipCodec.encode(header + data))
    }

    private companion object {
        const val OP_FLASH_BEGIN = 0x02
        const val OP_FLASH_WRITE = 0x03
        const val OP_FLASH_END = 0x05
        const val OP_SYNC = 0x08
    }
}
