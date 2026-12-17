package com.microide.feature.usb.upload

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.DeviceKind
import com.microide.feature.usb.serial.SerialTransport
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Real AVR STK500v1 / Optiboot firmware uploader over [SerialTransport] (MI-125 / P0-04).
 *
 * Implements byte-exact `avrdude -c arduino` wire framing:
 * - Decodes ASCII Intel HEX (`.hex` produced by `arduino-cli` for AVR) into raw flash bytes via [IntelHexParser]
 * - Pulses DTR/RTS auto-reset to enter Optiboot on Uno/Nano/Pro Mini
 * - `STK_GET_SYNC (0x30 0x20)` -> `STK_ENTER_PROGMODE (0x50 0x20)` ->
 *   per flash page: `STK_LOAD_ADDRESS (0x55 addrLo addrHi 0x20)` + `STK_PROG_PAGE (0x64 lenHi lenLo 'F' <bytes> 0x20)` ->
 *   `STK_LEAVE_PROGMODE (0x51 0x20)`
 */
class Stk500Uploader(
    private val autoResetPulseMs: Long = 100L,
    private val postResetBootloaderWaitMs: Long = 250L,
) : FirmwareUploader {

    override val protocol: UploadProtocol = UploadProtocol.AVR_STK500

    override fun supports(artifact: FirmwareArtifact): Boolean =
        UploadProtocol.fromFqbn(artifact.boardFqbn) == UploadProtocol.AVR_STK500

    override suspend fun upload(
        transport: SerialTransport,
        artifact: FirmwareArtifact,
        options: UploadOptions,
        onEvent: (UploadEvent) -> Unit,
    ): UploadResult = coroutineScope {
        val reader = ByteReader()
        val pump = launch { transport.incoming.collect { reader.feed(it) } }

        val result = runCatching {
            if (artifact.bytes.isEmpty()) throw StkException(AppError.Validation("bytes", "upload.empty_artifact"))
            options.validate().let { if (it is AppResult.Failure) throw StkException(it.error) }

            val rawFirmware = if (IntelHexParser.isIntelHex(artifact.bytes)) {
                try {
                    IntelHexParser.parse(artifact.bytes)
                } catch (e: IllegalArgumentException) {
                    throw StkException(AppError.Validation("intel_hex", e.message ?: "Invalid Intel HEX image"))
                }
            } else {
                artifact.bytes
            }

            val total = rawFirmware.size
            onEvent(UploadEvent.Started(total, protocol))
            onEvent(UploadEvent.Handshaking)
            pulseAutoReset(transport)
            reader.drain()
            getSync(reader, transport)
            command(reader, transport, byteArrayOf(STK_ENTER_PROGMODE.toByte(), CRC_EOP.toByte()))

            val pageSize = options.chunkSize
            var offset = 0
            while (offset < total) {
                if (!coroutineContext.isActive) throw StkException(AppError.Device(DeviceKind.DISCONNECTED, "cancelled"))
                val end = minOf(offset + pageSize, total)
                val page = rawFirmware.copyOfRange(offset, end)
                val wordAddress = offset / 2
                // STK_LOAD_ADDRESS: 16-bit little-endian word address
                command(
                    reader,
                    transport,
                    byteArrayOf(
                        STK_LOAD_ADDRESS.toByte(),
                        (wordAddress and 0xFF).toByte(),
                        ((wordAddress ushr 8) and 0xFF).toByte(),
                        CRC_EOP.toByte(),
                    ),
                )
                progPage(reader, transport, page)
                offset = end
                onEvent(UploadEvent.Progress(offset, total))
            }

            command(reader, transport, byteArrayOf(STK_LEAVE_PROGMODE.toByte(), CRC_EOP.toByte()))
            onEvent(UploadEvent.Rebooting)
            onEvent(UploadEvent.Succeeded(total))
            UploadResult.Success(total) as UploadResult
        }.getOrElse { error ->
            val appError = if (error is StkException) error.error else AppError.Unexpected(error)
            onEvent(UploadEvent.Failed(appError))
            UploadResult.Failure(appError)
        }

        pump.cancel()
        reader.close()
        result
    }

    private suspend fun pulseAutoReset(transport: SerialTransport) {
        if (autoResetPulseMs <= 0L && postResetBootloaderWaitMs <= 0L) return
        runCatching {
            transport.setControlLines(dtr = false, rts = false)
            if (autoResetPulseMs > 0L) delay(autoResetPulseMs)
            transport.setControlLines(dtr = true, rts = true)
            if (postResetBootloaderWaitMs > 0L) delay(postResetBootloaderWaitMs)
        }
    }

    private suspend fun getSync(reader: ByteReader, transport: SerialTransport) {
        val syncFrame = byteArrayOf(STK_GET_SYNC.toByte(), CRC_EOP.toByte())
        repeat(SYNC_ATTEMPTS) {
            transport.write(syncFrame)
            val inSync = withTimeoutOrNull(SYNC_TIMEOUT_MS) {
                val first = reader.readByte()
                val second = reader.readByte()
                first == STK_INSYNC && second == STK_OK
            } ?: false
            if (inSync) return
        }
        throw StkException(AppError.Device(DeviceKind.NOT_FOUND, "Arduino bootloader is not responding to STK_GET_SYNC"))
    }

    private suspend fun progPage(reader: ByteReader, transport: SerialTransport, page: ByteArray) {
        // STK_PROG_PAGE: [0x64, lenHi, lenLo, 'F' (0x46), <page bytes...>, CRC_EOP (0x20)]
        val frame = ByteArray(4 + page.size + 1)
        frame[0] = STK_PROG_PAGE.toByte()
        frame[1] = ((page.size ushr 8) and 0xFF).toByte()
        frame[2] = (page.size and 0xFF).toByte()
        frame[3] = MEMTYPE_FLASH.toByte()
        page.copyInto(frame, destinationOffset = 4)
        frame[4 + page.size] = CRC_EOP.toByte()
        command(reader, transport, frame)
    }

    private suspend fun command(reader: ByteReader, transport: SerialTransport, frame: ByteArray) {
        transport.write(frame)
        val inSync = withTimeoutOrNull(CMD_TIMEOUT_MS) { reader.readByte() }
            ?: throw StkException(AppError.Device(DeviceKind.IO, "bootloader timed out waiting for STK_INSYNC"))
        if (inSync != STK_INSYNC) {
            val hex = inSync.and(0xFF).toString(16).uppercase().padStart(2, '0')
            throw StkException(AppError.Device(DeviceKind.IO, "bootloader out of sync (0x$hex)"))
        }
        val status = withTimeoutOrNull(CMD_TIMEOUT_MS) { reader.readByte() }
            ?: throw StkException(AppError.Device(DeviceKind.IO, "bootloader timed out waiting for STK_OK"))
        if (status != STK_OK) {
            val hex = status.and(0xFF).toString(16).uppercase().padStart(2, '0')
            throw StkException(AppError.Device(DeviceKind.IO, "bootloader status 0x$hex"))
        }
    }

    private class ByteReader {
        private val buffer = ArrayDeque<Byte>()
        private val signal = Channel<Unit>(Channel.UNLIMITED)

        fun feed(chunk: ByteArray) {
            for (byte in chunk) buffer.addLast(byte)
            repeat(chunk.size) { signal.trySend(Unit) }
        }

        fun drain() {
            buffer.clear()
            while (signal.tryReceive().isSuccess) {
                // drain stale signals
            }
        }

        suspend fun readByte(): Int {
            while (buffer.isEmpty()) signal.receive()
            return buffer.removeFirst().toInt() and 0xFF
        }

        fun close() = signal.close()
    }

    private class StkException(val error: AppError) : RuntimeException()

    companion object {
        private const val STK_OK = 0x10
        private const val STK_INSYNC = 0x14
        private const val CRC_EOP = 0x20
        private const val STK_GET_SYNC = 0x30
        private const val STK_ENTER_PROGMODE = 0x50
        private const val STK_LEAVE_PROGMODE = 0x51
        private const val STK_LOAD_ADDRESS = 0x55
        private const val STK_PROG_PAGE = 0x64
        private const val MEMTYPE_FLASH = 0x46 // 'F'
        private const val SYNC_ATTEMPTS = 8
        private const val SYNC_TIMEOUT_MS = 400L
        private const val CMD_TIMEOUT_MS = 2000L
    }
}

/** CRC16-CCITT (poly 0x1021, init 0xFFFF) over [data]. */
internal fun crc16(data: ByteArray): Int {
    var crc = 0xFFFF
    for (byte in data) {
        crc = crc xor ((byte.toInt() and 0xFF) shl 8)
        repeat(8) {
            crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1
            crc = crc and 0xFFFF
        }
    }
    return crc
}
