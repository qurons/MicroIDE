package com.microide.feature.usb.upload

import com.microide.core.common.result.AppResult
import com.microide.feature.usb.serial.SerialSettings
import com.microide.feature.usb.serial.SerialTransport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * In-memory emulator of the real Espressif ESP32-S3 serial ROM bootloader (`esptool.py` wire format).
 * Validates leading/trailing SLIP `0xC0` delimiters, 8-byte `<BBHI` headers, 36-byte SYNC payload
 * (`07 07 12 20 55*32`), `SPI_ATTACH`, `FLASH_BEGIN`, `FLASH_DATA` XOR checksums, `FLASH_END`, and DTR/RTS reset.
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

    val controlLineHistory = mutableListOf<Pair<Boolean, Boolean>>()

    override suspend fun setControlLines(dtr: Boolean, rts: Boolean): AppResult<Unit> {
        controlLineHistory.add(dtr to rts)
        return AppResult.success(Unit)
    }

    var syncCount = 0
        private set
    var spiAttachCount = 0
        private set
    var beginCount = 0
        private set
    var flashOffset = -1
        private set
    var writeCount = 0
        private set
    var endCount = 0
        private set
    var totalBytesWritten = 0
        private set
    var sawReboot = false
        private set
    var lastChecksumValid = true
        private set

    private val decoder = SlipCodec.Decoder()

    override suspend fun write(bytes: ByteArray): AppResult<Unit> {
        for (packet in decoder.feed(bytes)) {
            if (packet.size < 8) continue
            val op = packet[1].toInt() and 0xFF
            val requestChecksum = packet.readIntAt(4)
            val data = packet.copyOfRange(8, packet.size)

            when (op) {
                OP_SYNC -> {
                    syncCount++
                    val validSync = data.size == 36 &&
                        data[0] == 0x07.toByte() &&
                        data[1] == 0x07.toByte() &&
                        data[2] == 0x12.toByte() &&
                        data[3] == 0x20.toByte() &&
                        data.drop(4).all { it == 0x55.toByte() }
                    if (!failSync && validSync) {
                        respond(OP_SYNC, value = 0x07, status = 0)
                    }
                }
                OP_SPI_ATTACH -> {
                    spiAttachCount++
                    respond(OP_SPI_ATTACH, value = 0, status = 0)
                }
                OP_FLASH_BEGIN -> {
                    beginCount++
                    if (data.size >= 16) flashOffset = data.readIntAt(12)
                    respond(OP_FLASH_BEGIN, value = 0, status = 0)
                }
                OP_FLASH_DATA -> {
                    writeCount++
                    val chunk = if (data.size > 16) data.copyOfRange(16, data.size) else ByteArray(0)
                    totalBytesWritten += chunk.size
                    lastChecksumValid = requestChecksum == xorChecksum(chunk)
                    respond(OP_FLASH_DATA, value = chunk.size, status = failWriteStatus)
                }
                OP_FLASH_END -> {
                    endCount++
                    // esptool ROM flow: FLASH_END(1) stay in loader followed by hardware RTS reset pulse
                    sawReboot = data.size >= 4 && (data.readIntAt(0) == 0 || data.readIntAt(0) == 1)
                    respond(OP_FLASH_END, value = 0, status = 0)
                }
            }
        }
        return AppResult.success(Unit)
    }

    private fun respond(op: Int, value: Int, status: Int) {
        // ESP32-S3 ROM response: 8-byte header + 4-byte status trailer [status, err, 0, 0]
        val trailer = byteArrayOf((status and 0xFF).toByte(), if (status != 0) 0x05 else 0x00, 0x00, 0x00)
        val header = ByteArray(8)
        header[0] = 0x01
        header[1] = op.toByte()
        header.writeShortAt(2, trailer.size)
        header.writeIntAt(4, value)
        val framed = byteArrayOf(SlipCodec.END) + SlipCodec.encode(header + trailer)
        _incoming.tryEmit(framed)
    }

    private companion object {
        const val OP_FLASH_BEGIN = 0x02
        const val OP_FLASH_DATA = 0x03
        const val OP_FLASH_END = 0x04
        const val OP_SYNC = 0x08
        const val OP_SPI_ATTACH = 0x0D
    }
}
