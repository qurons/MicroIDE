package com.microide.feature.usb.upload

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.DeviceKind
import com.microide.feature.usb.serial.SerialTransport
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Arduino Uno (ATmega16U2 USB bootloader) firmware uploader using the STK500 v1 protocol over a
 * [SerialTransport] (MI-125). State machine: `get_sync → (load_address → load_page → page_erase →
 * page_write) per flash page → leave_programming_mode`, mirroring avrdude's `arduino` protocol.
 *
 * Byte-exact CRC / timing / DTR bootloader-entry are validated against real hardware in MI-155; the command
 * sequence, addressing, page flow and status handling are exercised here against [FakeArduinoBootloader].
 * Built on the MI-123 [FirmwareUploader] contract so the UI stays library-agnostic.
 */
class Stk500Uploader : FirmwareUploader {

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

            val total = artifact.bytes.size
            onEvent(UploadEvent.Started(total, protocol))
            onEvent(UploadEvent.Handshaking)
            getSync(reader, transport)

            val pageSize = options.chunkSize
            var offset = 0
            while (offset < total) {
                if (!coroutineContext.isActive) throw StkException(AppError.Device(DeviceKind.DISCONNECTED, "cancelled"))
                val end = minOf(offset + pageSize, total)
                val page = artifact.bytes.copyOfRange(offset, end)
                val wordAddress = offset / 2
                command(reader, transport, CM_LOAD_ADDRESS, addressBytes(wordAddress))
                loadPage(reader, transport, page)
                command(reader, transport, CM_PAGE_ERASE, addressBytes(wordAddress))
                command(reader, transport, CM_PAGE_WRITE, addressBytes(wordAddress))
                offset = end
                onEvent(UploadEvent.Progress(offset, total))
            }

            command(reader, transport, CM_LEAVE_BOOT, ByteArray(0))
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

    private suspend fun getSync(reader: ByteReader, transport: SerialTransport) {
        repeat(SYNC_ATTEMPTS) {
            transport.write(byteArrayOf(CM_GET_SYNC.toByte()))
            val inSync = withTimeoutOrNull(SYNC_TIMEOUT_MS) {
                val first = reader.readByte()
                val second = reader.readByte()
                first == STK_INSYNC && second == STK_OK
            } ?: false
            if (inSync) return
        }
        throw StkException(AppError.Device(DeviceKind.NOT_FOUND, "Arduino bootloader is not responding to GET_SYNC"))
    }

    private suspend fun loadPage(reader: ByteReader, transport: SerialTransport, page: ByteArray) {
        val crc = crc16(page)
        val payload = ByteArray(2 + page.size + 2)
        payload[0] = ((page.size ushr 8) and 0xFF).toByte()
        payload[1] = (page.size and 0xFF).toByte()
        page.copyInto(payload, 2)
        payload[2 + page.size] = ((crc ushr 8) and 0xFF).toByte()
        payload[3 + page.size] = (crc and 0xFF).toByte()
        command(reader, transport, CM_LOAD_PAGE, payload)
    }

    private suspend fun command(reader: ByteReader, transport: SerialTransport, opcode: Int, payload: ByteArray) {
        transport.write(byteArrayOf(opcode.toByte()) + payload)
        val inSync = reader.readByte()
        if (inSync != STK_INSYNC) {
            val hex = inSync.and(0xFF).toString(16).uppercase().padStart(2, '0')
            throw StkException(AppError.Device(DeviceKind.IO, "bootloader out of sync (0x$hex)"))
        }
        val status = reader.readByte()
        if (status != STK_OK) {
            val hex = status.and(0xFF).toString(16).uppercase().padStart(2, '0')
            throw StkException(AppError.Device(DeviceKind.IO, "bootloader status 0x$hex"))
        }
    }

    private fun addressBytes(wordAddress: Int): ByteArray = byteArrayOf(
        ((wordAddress ushr 24) and 0xFF).toByte(),
        ((wordAddress ushr 16) and 0xFF).toByte(),
        ((wordAddress ushr 8) and 0xFF).toByte(),
        (wordAddress and 0xFF).toByte(),
    )

    private class ByteReader {
        private val buffer = ArrayDeque<Byte>()
        private val signal = Channel<Unit>(Channel.UNLIMITED)

        fun feed(chunk: ByteArray) {
            for (byte in chunk) buffer.addLast(byte)
            repeat(chunk.size) { signal.trySend(Unit) }
        }

        suspend fun readByte(): Int {
            while (buffer.isEmpty()) signal.receive()
            return buffer.removeFirst().toInt() and 0xFF
        }

        fun close() = signal.close()
    }

    private class StkException(val error: AppError) : RuntimeException()

    companion object {
        private const val CM_GET_SYNC = 0x30
        private const val CM_LOAD_ADDRESS = 0x46
        private const val CM_PAGE_ERASE = 0x47
        private const val CM_PAGE_WRITE = 0x48
        private const val CM_LOAD_PAGE = 0x64
        private const val CM_LEAVE_BOOT = 0x55
        private const val STK_INSYNC = 0x14
        private const val STK_OK = 0x10
        private const val SYNC_ATTEMPTS = 5
        private const val SYNC_TIMEOUT_MS = 1000L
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
